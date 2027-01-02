package com.gonggugonggu.groupbuy;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gonggugonggu.groupbuy.service.GroupBuyClosingService;
import com.gonggugonggu.groupbuy.service.GroupBuyOpeningScheduler;
import com.gonggugonggu.groupbuy.service.GroupBuyService;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

import static java.time.temporal.ChronoUnit.HOURS;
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
class GroupBuyFlowIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired EntityManager entityManager;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired GroupBuyOpeningScheduler openingScheduler;
    @Autowired GroupBuyService groupBuyService;
    @Autowired GroupBuyClosingService closingService;

    @Test
    void opensMoreThanOneBatchWithoutSkippingRowsAndResetsExpiredReservations() throws Exception {
        Client owner = operator();
        long productId = createProduct(owner);
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        mvc.perform(multipart("/operator/products/{id}/images", productId)
                .file(new MockMultipartFile("file", "test.png", "image/png", png))
                .param("kind", "THUMBNAIL").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isCreated());
        Instant hour = Instant.now().truncatedTo(HOURS);
        for (int i = 0; i < 102; i++) {
            Instant end = i == 50 ? hour.minus(1, HOURS) : hour.plus(2, HOURS);
            jdbc.update("INSERT INTO group_buys (product_id, title, unit_price, target_quantity, max_quantity, "
                            + "starts_at, ends_at, status, created_at, updated_at) VALUES (?, ?, 100, 1, 10, ?, ?, "
                            + "'SCHEDULED', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))",
                    productId, "예약 " + i, LocalDateTime.ofInstant(hour.minus(2, HOURS), ZoneOffset.UTC), LocalDateTime.ofInstant(end, ZoneOffset.UTC));
        }
        // A future reservation must not be opened by this run.
        jdbc.update("INSERT INTO group_buys (product_id, title, unit_price, target_quantity, max_quantity, "
                        + "starts_at, ends_at, status, created_at, updated_at) VALUES (?, '미래 예약', 100, 1, 10, ?, ?, "
                        + "'SCHEDULED', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))",
                productId, LocalDateTime.ofInstant(hour.plus(2, HOURS), ZoneOffset.UTC), LocalDateTime.ofInstant(hour.plus(3, HOURS), ZoneOffset.UTC));
        openingScheduler.openDueGroupBuys();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM group_buys WHERE product_id = ? AND status = 'OPEN'",
                Integer.class, productId)).isEqualTo(101);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM group_buys WHERE product_id = ? AND status = 'DRAFT'",
                Integer.class, productId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM group_buys WHERE product_id = ? AND status = 'SCHEDULED'",
                Integer.class, productId)).isEqualTo(1);
    }

    @Test
    void scheduledGroupBuyOpensAutomaticallyAndProductHistoryIsPreserved() throws Exception {
        Client owner = operator();
        long productId = createProduct(owner);
        Map<String, Object> dates = new HashMap<>(request(productId, "예약 독서등"));
        dates.put("startsAt", Instant.now().truncatedTo(HOURS).plus(2, HOURS).toString());
        dates.put("endsAt", Instant.now().truncatedTo(HOURS).plus(3, HOURS).toString());
        long groupBuyId = id(mvc.perform(post("/operator/group-buys").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(dates))).andExpect(status().isCreated()).andReturn());

        mvc.perform(post("/operator/group-buys/{id}/schedule", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        long imageId = id(mvc.perform(multipart("/operator/products/{id}/images", productId)
                .file(new MockMultipartFile("file", "cup.png", "image/png", png))
                .param("kind", "THUMBNAIL").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/operator/group-buys/{id}/schedule", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SCHEDULED"));
        mvc.perform(get("/group-buys/{id}", groupBuyId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
        mvc.perform(get("/group-buys").param("status", "SCHEDULED").param("productId", Long.toString(productId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(groupBuyId));
        mvc.perform(get("/group-buys/{id}/images/{imageId}", groupBuyId, imageId))
                .andExpect(status().isOk()).andExpect(content().bytes(png));
        Client buyer = signupAndLogin(false);
        mvc.perform(post("/group-buys/{id}/orders", groupBuyId).session(buyer.session())
                        .header("X-CSRF-TOKEN", buyer.token()).header("X-Idempotency-Key", "scheduled-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1,\"pointAmount\":0,\"addressId\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_CONFLICT"))
                .andExpect(result -> assertThat(result.getResolvedException())
                        .hasMessage("모집 중인 공동구매가 아닙니다."));
        assertThat(jdbc.queryForObject("SELECT reserved_quantity FROM group_buys WHERE id = ?",
                Integer.class, groupBuyId)).isZero();
        mvc.perform(delete("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        mvc.perform(delete("/operator/products/{id}/images/{imageId}", productId, imageId)
                .session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isConflict());
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"새 독서등\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of(
                        "startsAt", Instant.now().truncatedTo(HOURS).minus(1, HOURS).toString()))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/operator/group-buys/{id}/open", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());

        jdbc.update("UPDATE group_buys SET starts_at = ? WHERE id = ?",
                LocalDateTime.ofInstant(Instant.now().truncatedTo(HOURS).minus(1, HOURS), ZoneOffset.UTC),
                groupBuyId);
        openingScheduler.openDueGroupBuys();
        mvc.perform(get("/operator/group-buys/{id}", groupBuyId).session(owner.session()))
                .andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.productName").value("새 독서등"));
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"공개 후 변경\"}"))
                .andExpect(status().isConflict());
        mvc.perform(delete("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        closingService.process(groupBuyId, Instant.now().plus(4, HOURS));
        mvc.perform(delete("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isNoContent());
        mvc.perform(get("/operator/products").session(owner.session()))
                .andExpect(content().json("[]"));
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.productName").value("새 독서등"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE id = ? AND archived_at IS NOT NULL",
                Integer.class, productId)).isEqualTo(1);
    }

    @Test
    void draftMustBeDeletedBeforeUnusedProduct() throws Exception {
        Client owner = operator();
        Client other = operator();
        long productId = createProduct(owner);
        long groupBuyId = id(mvc.perform(post("/operator/group-buys").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request(productId, "삭제할 초안"))))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(delete("/operator/group-buys/{id}", groupBuyId).session(other.session())
                .header("X-CSRF-TOKEN", other.token())).andExpect(status().isNotFound());
        mvc.perform(delete("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        mvc.perform(delete("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isNoContent());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        mvc.perform(multipart("/operator/products/{id}/images", productId)
                .file(new MockMultipartFile("file", "item.png", "image/png", png))
                .param("kind", "THUMBNAIL").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isCreated());
        mvc.perform(delete("/operator/products/{id}", productId).session(other.session())
                .header("X-CSRF-TOKEN", other.token())).andExpect(status().isNotFound());
        mvc.perform(delete("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE id = ?", Integer.class, productId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_images WHERE product_id = ?",
                Integer.class, productId)).isZero();
    }

    @Test
    void missedScheduleReturnsToPrivateDraftAndCanBeRemoved() throws Exception {
        Client owner = operator();
        long productId = createProduct(owner);
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        mvc.perform(multipart("/operator/products/{id}/images", productId)
                .file(new MockMultipartFile("file", "item.png", "image/png", png))
                .param("kind", "THUMBNAIL").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isCreated());
        Map<String, Object> dates = new HashMap<>(request(productId, "예약 종료"));
        dates.put("startsAt", Instant.now().truncatedTo(HOURS).plus(2, HOURS).plusSeconds(60).toString());
        dates.put("endsAt", Instant.now().truncatedTo(HOURS).plus(3, HOURS).toString());
        long groupBuyId = id(mvc.perform(post("/operator/group-buys").session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(dates))).andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/operator/group-buys/{id}/schedule", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        mvc.perform(patch("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("startsAt",
                        Instant.now().truncatedTo(HOURS).minus(1, HOURS).toString()))))
                .andExpect(status().isOk());
        mvc.perform(post("/operator/group-buys/{id}/schedule", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isConflict());
        mvc.perform(patch("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("startsAt",
                        Instant.now().truncatedTo(HOURS).plus(2, HOURS).toString()))))
                .andExpect(status().isOk());
        mvc.perform(post("/operator/group-buys/{id}/schedule", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isOk());
        mvc.perform(patch("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("endsAt",
                        Instant.now().truncatedTo(HOURS).plus(3, HOURS).plusSeconds(60).toString()))))
                .andExpect(status().isBadRequest());
        groupBuyService.openScheduled(groupBuyId, Instant.now().plus(4, HOURS));
        mvc.perform(get("/operator/group-buys/{id}", groupBuyId).session(owner.session()))
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mvc.perform(get("/group-buys/{id}", groupBuyId)).andExpect(status().isNotFound());
        mvc.perform(delete("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isNoContent());
    }

    @Test
    void draftStaysPrivateAndPublishedGroupBuyIsSearchable() throws Exception {
        Client owner = operator();
        Client other = operator();
        long productId = createProduct(owner);
        MvcResult created = mvc.perform(post("/operator/group-buys").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request(productId, "휴대용 컵 공동구매"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        long groupBuyId = id(created);

        mvc.perform(get("/group-buys")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/group-buys/{id}", groupBuyId)).andExpect(status().isNotFound());
        mvc.perform(post("/operator/group-buys/{id}/open", groupBuyId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isConflict());

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1};
        long imageId = id(mvc.perform(multipart("/operator/products/{id}/images", productId)
                        .file(new MockMultipartFile("file", "cup.png", "image/png", png))
                        .param("kind", "THUMBNAIL").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(patch("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"새 컵 공동구매\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("새 컵 공동구매"));
        mvc.perform(post("/operator/group-buys/{id}/open", groupBuyId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN"));

        String publicImage = "/group-buys/" + groupBuyId + "/images/" + imageId;
        mvc.perform(get("/group-buys").param("q", "새 컵").param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].thumbnailUrl").value(publicImage));
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productName").value("휴대용 컵"));
        mvc.perform(get(publicImage)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(png));
        mvc.perform(get("/group-buys").param("q", "없는 검색어"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/group-buys").param("status", "DRAFT"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/operator/group-buys/{id}", groupBuyId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"공개 후 변경\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/operator/products/{id}", productId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"공개 후 변경\"}"))
                .andExpect(status().isConflict());
        mvc.perform(delete("/operator/products/{id}/images/{imageId}", productId, imageId)
                        .session(owner.session()).header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isConflict());

        mvc.perform(get("/operator/group-buys/{id}", groupBuyId).session(other.session()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/operator/group-buys").session(other.session())
                        .header("X-CSRF-TOKEN", other.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request(productId, "가로채기"))))
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history "
                + "WHERE version = '6' AND success = 1", Integer.class)).isEqualTo(1);

        // A configured but never-published direct sale must not leak its price or a broken product link.
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":12000,\"saleEnabled\":false,\"stockQuantity\":10}"))
                .andExpect(status().isOk());
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value(15000))
                .andExpect(jsonPath("$.salePrice").value((Object) null))
                .andExpect(jsonPath("$.productDetailAvailable").value(false));
        mvc.perform(get("/products/{id}", productId)).andExpect(status().isNotFound());

        mvc.perform(patch("/operator/products/{id}/sale", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":12000,\"saleEnabled\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value(15000))
                .andExpect(jsonPath("$.salePrice").value(12000))
                .andExpect(jsonPath("$.productDetailAvailable").value(true));
        mvc.perform(get("/group-buys").param("q", "새 컵"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].regularPrice").value(15000))
                .andExpect(jsonPath("$.content[0].productDetailAvailable").value(true));
        mvc.perform(get("/products/{id}", productId)).andExpect(status().isOk());

        // Paused and sold-out products keep their public detail; the price is the current value.
        mvc.perform(patch("/operator/products/{id}/sale", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"salePrice\":13000,\"saleEnabled\":false,\"stockQuantity\":0}"))
                .andExpect(status().isOk());
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salePrice").value(13000))
                .andExpect(jsonPath("$.productDetailAvailable").value(true));
        mvc.perform(get("/products/{id}", productId)).andExpect(status().isOk());

        closingService.process(groupBuyId, Instant.now().plus(2, HOURS));
        mvc.perform(delete("/operator/products/{id}", productId).session(owner.session())
                .header("X-CSRF-TOKEN", owner.token())).andExpect(status().isNoContent());
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value(15000))
                .andExpect(jsonPath("$.salePrice").value((Object) null))
                .andExpect(jsonPath("$.productDetailAvailable").value(false));
        mvc.perform(get("/products/{id}", productId)).andExpect(status().isNotFound());
        jdbc.update("UPDATE products SET regular_price = NULL WHERE id = ?", productId);
        mvc.perform(get("/group-buys/{id}", groupBuyId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.regularPrice").value((Object) null));

    }

    @Test
    @Transactional
    void productHistoryFiltersPrivateAndOtherProductsAndPagesActiveFirst() throws Exception {
        Client owner = operator();
        long productId = createProduct(owner);
        long otherProductId = createProduct(owner);
        long open = historyFixture(owner, productId, "OPEN", 1);
        long secondOpen = historyFixture(owner, productId, "OPEN", 1);
        long succeeded = historyFixture(owner, productId, "SUCCEEDED", 2);
        long failed = historyFixture(owner, productId, "FAILED", 3);
        long closing = historyFixture(owner, productId, "CLOSING", 4);
        long expiredOpen = historyFixture(owner, productId, "OPEN", 5);
        jdbc.update("UPDATE group_buys SET ends_at = ? WHERE id = ?",
                LocalDateTime.ofInstant(Instant.now().minusSeconds(60), ZoneOffset.UTC), expiredOpen);
        historyFixture(owner, productId, "DRAFT", 6);
        long scheduled = historyFixture(owner, productId, "SCHEDULED", 7);
        historyFixture(owner, otherProductId, "OPEN", 8);
        entityManager.clear();

        String product = Long.toString(productId);
        mvc.perform(get("/group-buys").param("productId", product).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(4))
                .andExpect(jsonPath("$.content[0].id").value(secondOpen))
                .andExpect(jsonPath("$.content[1].id").value(open));
        mvc.perform(get("/group-buys").param("productId", product).param("size", "2").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(scheduled))
                .andExpect(jsonPath("$.content[1].id").value(expiredOpen));
        mvc.perform(get("/group-buys").param("productId", product).param("size", "2").param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(closing))
                .andExpect(jsonPath("$.content[1].id").value(failed));
        mvc.perform(get("/group-buys").param("productId", product).param("size", "2").param("page", "3"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(succeeded));
        mvc.perform(get("/group-buys").param("productId", product).param("status", "SUCCEEDED")
                        .param("q", "이력"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(succeeded));
        mvc.perform(get("/group-buys").param("productId", product).param("q", "없는 제목"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/group-buys").param("productId", Long.toString(Long.MAX_VALUE)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        for (String invalid : new String[]{"0", "-1", "abc"}) {
            mvc.perform(get("/group-buys").param("productId", invalid)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/group-buys").param("status", "DRAFT")).andExpect(status().isBadRequest());
        mvc.perform(get("/group-buys").param("phase", "UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get("/group-buys").param("productId", product).param("phase", "ONGOING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(secondOpen));
        mvc.perform(get("/group-buys").param("productId", product).param("phase", "UPCOMING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(scheduled));
        mvc.perform(get("/group-buys").param("productId", product).param("phase", "CLOSED")
                        .param("q", "이력").param("size", "2").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(failed))
                .andExpect(jsonPath("$.content[1].id").value(succeeded));
        mvc.perform(get("/group-buys").param("productId", product).param("phase", "CLOSED").param("status", "OPEN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(expiredOpen));
        mvc.perform(get("/group-buys").param("productId", product).param("phase", "UPCOMING").param("q", "없는 제목"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        // Without a product filter, existing latest-first search ordering is preserved.
        mvc.perform(get("/group-buys").param("q", "이력-" + productId + "-"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.content[0].id").value(scheduled));
    }

    private long historyFixture(Client owner, long productId, String status, int day) throws Exception {
        long id = id(mvc.perform(post("/operator/group-buys").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request(productId, "이력-" + productId + "-" + status))))
                .andExpect(status().isCreated()).andReturn());
        jdbc.update("UPDATE group_buys SET status = ?, created_at = ? WHERE id = ?",
                status, LocalDateTime.of(2026, 1, day, 0, 0), id);
        return id;
    }

    @Test
    void invalidRangeAndMemberRoleAreRejected() throws Exception {
        Client member = signupAndLogin(false);
        mvc.perform(get("/operator/group-buys").session(member.session()))
                .andExpect(status().isForbidden());
        Client owner = operator();
        long productId = createProduct(owner);
        Map<String, Object> invalid = Map.of("productId", productId, "title", "잘못된 수량",
                "unitPrice", 1000, "targetQuantity", 3, "maxQuantity", 2,
                "startsAt", Instant.now().minusSeconds(10).toString(),
                "endsAt", Instant.now().plusSeconds(3600).toString());
        mvc.perform(post("/operator/group-buys").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/operator/group-buys").session(owner.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request(productId, "CSRF 없음"))))
                .andExpect(status().isForbidden());
    }

    private Map<String, Object> request(long productId, String title) {
        return Map.of("productId", productId, "title", title, "unitPrice", 10000,
                "targetQuantity", 2, "maxQuantity", 5,
                "startsAt", Instant.now().minusSeconds(60).toString(),
                "endsAt", Instant.now().plusSeconds(3600).toString());
    }

    private long createProduct(Client owner) throws Exception {
        MvcResult created = mvc.perform(post("/operator/products").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"휴대용 컵\",\"description\":\"튼튼한 컵\",\"category\":\"생활\",\"regularPrice\":15000}"))
                .andExpect(status().isCreated()).andReturn();
        return id(created);
    }

    private long id(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Client operator() throws Exception {
        return signupAndLogin(true);
    }

    private Client signupAndLogin(boolean operator) throws Exception {
        String email = "groupbuy-" + UUID.randomUUID() + "@example.com";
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
        MvcResult refreshed = mvc.perform(get("/auth/csrf").session(session)).andReturn();
        return new Client(session, json.readTree(refreshed.getResponse().getContentAsString())
                .get("token").asText());
    }

    private record Client(MockHttpSession session, String token) {
    }
}
