package com.gonggugonggu.product;

import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProductFlowIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired EntityManager entityManager;

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void operatorManagesOwnProductAndImages() throws Exception {
        Client owner = operator("owner-" + UUID.randomUUID() + "@example.com");
        MvcResult created = mvc.perform(post("/operator/products").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "  휴대용 컵  ", "description", "튼튼한 컵", "category", "생활",
                                "regularPrice", 15000))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("휴대용 컵"))
                .andExpect(jsonPath("$.regularPrice").value(15000))
                .andExpect(jsonPath("$.thumbnailUrl").doesNotExist())
                .andReturn();
        long productId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        MockMultipartFile thumbnail = new MockMultipartFile("file", "cup.png", "image/png", png);
        MvcResult uploaded = mvc.perform(multipart("/operator/products/{id}/images", productId)
                        .file(thumbnail).param("kind", "THUMBNAIL")
                        .session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andReturn();
        long imageId = json.readTree(uploaded.getResponse().getContentAsString()).get("id").asLong();
        String imageUrl = "/operator/products/" + productId + "/images/" + imageId;

        mvc.perform(get("/operator/products/{id}", productId).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thumbnailUrl").value(imageUrl));
        mvc.perform(get("/operator/products").session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(productId))
                .andExpect(jsonPath("$[0].regularPrice").value(15000))
                .andExpect(jsonPath("$[0].thumbnailUrl").value(imageUrl));
        mvc.perform(get(imageUrl).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(png));

        mvc.perform(multipart("/operator/products/{id}/images", productId)
                        .file(thumbnail).param("kind", "THUMBNAIL")
                        .session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("THUMBNAIL_ALREADY_EXISTS"));
        mvc.perform(multipart("/operator/products/{id}/images", productId)
                        .file(new MockMultipartFile("file", "bad.txt", "image/png", new byte[]{1, 2, 3}))
                        .param("kind", "DETAIL").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        MvcResult detailUpload = mvc.perform(multipart("/operator/products/{id}/images", productId)
                        .file(new MockMultipartFile("file", "detail.png", "image/png", png))
                        .param("kind", "DETAIL").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isCreated()).andReturn();
        long detailId = json.readTree(detailUpload.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/operator/products/{id}", productId).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detailImageUrls[0]").value(
                        "/operator/products/" + productId + "/images/" + detailId));

        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "새 컵", "regularPrice", 16000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("새 컵"))
                .andExpect(jsonPath("$.regularPrice").value(16000));

        Client other = operator("other-" + UUID.randomUUID() + "@example.com");
        mvc.perform(get("/operator/products/{id}", productId).session(other.session()))
                .andExpect(status().isNotFound());
        mvc.perform(get(imageUrl).session(other.session()))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/operator/products/{id}", productId).session(other.session())
                        .header("X-CSRF-TOKEN", other.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "가로챈 상품"))))
                .andExpect(status().isNotFound());
        mvc.perform(get("/operator/products").session(other.session()))
                .andExpect(status().isOk()).andExpect(content().json("[]"));

        mvc.perform(delete("/operator/products/{id}/images/{imageId}", productId, detailId)
                        .session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(delete(imageUrl).session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get(imageUrl).session(owner.session()))
                .andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' "
                + "AND success = 1", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE id = ? AND created_at IS NOT NULL "
                + "AND updated_at IS NOT NULL", Integer.class, productId)).isEqualTo(1);
    }

    @Test
    void rejectsMembersAndInvalidProductInput() throws Exception {
        mvc.perform(get("/operator/products")).andExpect(status().isUnauthorized());
        Client member = login("member-" + UUID.randomUUID() + "@example.com", false);
        mvc.perform(get("/operator/products").session(member.session())).andExpect(status().isForbidden());

        Client operator = operator("operator-" + UUID.randomUUID() + "@example.com");
        mvc.perform(post("/operator/products").session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "컵", "description", "설명", "category", "생활"))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/operator/products").session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "컵", "description", "설명", "category", "생활", "regularPrice", 0))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/operator/products").session(operator.session())
                        .header("X-CSRF-TOKEN", operator.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", " ", "description", "설명", "category", "생활"))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/operator/products").session(operator.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "컵", "description", "설명", "category", "생활"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void legacyPublishedProductAcceptsRegularPriceOnlyOnce() throws Exception {
        Client owner = operator("legacy-price-" + UUID.randomUUID() + "@example.com");
        MvcResult created = mvc.perform(post("/operator/products").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "기존 상품", "description", "설명", "category", "생활",
                                "regularPrice", 15000))))
                .andExpect(status().isCreated()).andReturn();
        long productId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        jdbc.update("UPDATE products SET regular_price = NULL WHERE id = ?", productId);
        jdbc.update("INSERT INTO group_buys (product_id, title, unit_price, target_quantity, "
                        + "max_quantity, paid_quantity, starts_at, ends_at, status, created_at, updated_at) "
                        + "VALUES (?, '이전 공동구매', 10000, 1, 2, 0, "
                        + "DATE_SUB(NOW(6), INTERVAL 2 DAY), DATE_SUB(NOW(6), INTERVAL 1 DAY), "
                        + "'SUCCEEDED', NOW(6), NOW(6))", productId);

        mvc.perform(get("/operator/products/{id}", productId).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value((Object) null));
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regularPrice\":18000,\"name\":\"변경 시도\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regularPrice\":18000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value(18000));
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regularPrice\":19000}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_PUBLISHED"));
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"변경 시도\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void directPublicationFreezesDetailsAndArchivedImagesRemainAvailable() throws Exception {
        Client owner = operator("direct-" + UUID.randomUUID() + "@example.com");
        long id = json.readTree(mvc.perform(post("/operator/products").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"컵\",\"description\":\"설명\",\"category\":\"생활\",\"regularPrice\":1000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        String salePath = "/operator/products/" + id + "/sale";
        String sale = "{\"salePrice\":900,\"stockQuantity\":2,\"saleEnabled\":true}";
        mvc.perform(get("/products/" + id)).andExpect(status().isNotFound());
        mvc.perform(patch(salePath).session(owner.session()).header("X-CSRF-TOKEN", owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(sale)).andExpect(status().isConflict());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        long imageId = json.readTree(mvc.perform(multipart("/operator/products/{id}/images", id)
                .file(new MockMultipartFile("file", "cup.png", "image/png", png)).param("kind", "THUMBNAIL")
                .session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        String publicImage = "/products/" + id + "/images/" + imageId;
        mvc.perform(get(publicImage)).andExpect(status().isNotFound());
        mvc.perform(patch(salePath).session(owner.session()).header("X-CSRF-TOKEN", owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(sale)).andExpect(status().isOk());
        mvc.perform(get(publicImage)).andExpect(status().isOk()).andExpect(content().bytes(png));
        mvc.perform(patch("/operator/products/" + id).session(owner.session()).header("X-CSRF-TOKEN", owner.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"수정\"}"))
                .andExpect(status().isConflict());
        mvc.perform(delete("/operator/products/{id}/images/{imageId}", id, imageId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        mvc.perform(delete("/operator/products/" + id).session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isConflict());
        mvc.perform(patch(salePath).session(owner.session()).header("X-CSRF-TOKEN", owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(sale.replace("true", "false"))).andExpect(status().isOk());
        mvc.perform(delete("/operator/products/" + id).session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/products/" + id)).andExpect(status().isNotFound());
        mvc.perform(get(publicImage)).andExpect(status().isOk()).andExpect(content().bytes(png));
    }

    @Test
    @Transactional
    void publicSaleFiltersUseAvailableStockAndExcludePrivateAndArchivedProducts() throws Exception {
        Client owner = operator("filters-" + UUID.randomUUID() + "@example.com");
        long selling = saleFixture(owner, true, 5, 2, true, false);
        long reservedOut = saleFixture(owner, true, 2, 2, true, false);
        long soldOut = saleFixture(owner, true, 0, 0, true, false);
        long paused = saleFixture(owner, false, 0, 0, true, false);
        saleFixture(owner, true, 5, 0, false, false);
        saleFixture(owner, false, 5, 0, true, true);
        entityManager.clear();
        mvc.perform(get("/products")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));
        mvc.perform(get("/products").param("saleStatus", "SELLING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(selling));
        mvc.perform(get("/products").param("saleStatus", "SOLD_OUT").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.content[0].id").value(soldOut));
        mvc.perform(get("/products").param("saleStatus", "SOLD_OUT").param("size", "1").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(reservedOut));
        mvc.perform(get("/products").param("saleStatus", "PAUSED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(paused));
        mvc.perform(get("/products").param("saleStatus", "UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get("/products").param("saleStatus", "SELLING").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/products").param("saleStatus", "SELLING").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
    }

    private long saleFixture(Client owner, boolean enabled, int stock, int reserved,
                             boolean published, boolean archived) throws Exception {
        long id = json.readTree(mvc.perform(post("/operator/products").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"필터 상품\",\"description\":\"설명\",\"category\":\"생활\",\"regularPrice\":1000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        jdbc.update("UPDATE products SET sale_enabled = ?, sale_price = 1000, stock_quantity = ?, "
                        + "reserved_quantity = ?, sale_published_at = ?, archived_at = ? WHERE id = ?",
                enabled, stock, reserved, published ? java.sql.Timestamp.from(java.time.Instant.now()) : null,
                archived ? java.sql.Timestamp.from(java.time.Instant.now()) : null, id);
        return id;
    }

    private Client operator(String email) throws Exception {
        return login(email, true);
    }

    private Client login(String email, boolean operator) throws Exception {
        MvcResult anonymous = mvc.perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) anonymous.getRequest().getSession(false);
        JsonNode csrf = json.readTree(anonymous.getResponse().getContentAsString());
        String token = csrf.get("token").asText();
        mvc.perform(post("/auth/signup").session(session).header("X-CSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isCreated());
        if (operator) {
            jdbc.update("UPDATE members SET role = 'OPERATOR' WHERE email = ?", email);
            entityManager.clear();
        }
        mvc.perform(post("/auth/login").session(session).header("X-CSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isNoContent());
        MvcResult refreshed = mvc.perform(get("/auth/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        return new Client(session, json.readTree(refreshed.getResponse().getContentAsString())
                .get("token").asText());
    }

    private record Client(MockHttpSession session, String token) {
    }
}
