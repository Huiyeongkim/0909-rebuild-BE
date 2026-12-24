package com.gonggugonggu.address;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AddressFlowIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test
    void memberManagesOwnAddressesAndOneDefault() throws Exception {
        Client owner = signupAndLogin();
        Client other = signupAndLogin();

        MvcResult firstCreated = mvc.perform(post("/me/addresses").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(address("첫 주소", false))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.createdAt").exists()).andReturn();
        long firstId = id(firstCreated);

        MvcResult secondCreated = mvc.perform(post("/me/addresses").session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(address("두 번째 주소", false))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(false)).andReturn();
        long secondId = id(secondCreated);

        mvc.perform(patch("/me/addresses/{id}", secondId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isDefault\":true,\"addressLine2\":\"101호\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.addressLine2").value("101호"));
        mvc.perform(get("/me/addresses").session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].isDefault").value(false))
                .andExpect(jsonPath("$[1].isDefault").value(true));
        mvc.perform(get("/me/addresses").session(other.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(patch("/me/addresses/{id}", secondId).session(other.session())
                        .header("X-CSRF-TOKEN", other.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"가로채기\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/me/addresses/{id}", secondId).session(other.session())
                        .header("X-CSRF-TOKEN", other.token()))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/me/addresses/{id}", secondId).session(owner.session())
                        .header("X-CSRF-TOKEN", owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/me/addresses").session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(firstId))
                .andExpect(jsonPath("$[0].isDefault").value(true));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history "
                + "WHERE version = '5' AND success = 1", Integer.class)).isEqualTo(1);
    }

    @Test
    void rejectsInvalidAndUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/me/addresses")).andExpect(status().isUnauthorized());
        Client member = signupAndLogin();
        mvc.perform(post("/me/addresses").session(member.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(address("주소", false))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/me/addresses").session(member.session())
                        .header("X-CSRF-TOKEN", member.token()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private Map<String, Object> address(String line1, boolean isDefault) {
        return Map.of("recipientName", "김회원", "phone", "01012345678", "postalCode", "12345",
                "addressLine1", line1, "isDefault", isDefault);
    }

    private long id(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Client signupAndLogin() throws Exception {
        String email = "address-" + UUID.randomUUID() + "@example.com";
        MvcResult anonymous = mvc.perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) anonymous.getRequest().getSession(false);
        JsonNode csrf = json.readTree(anonymous.getResponse().getContentAsString());
        String token = csrf.get("token").asText();
        mvc.perform(post("/auth/signup").session(session).header("X-CSRF-TOKEN", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isCreated());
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
