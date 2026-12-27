package com.gonggugonggu.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.demo-login.enabled=true")
@AutoConfigureMockMvc
@Testcontainers
class DemoLoginIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", MYSQL::getJdbcUrl);
        properties.add("spring.datasource.username", MYSQL::getUsername);
        properties.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void onlyFixedAccountsWithExpectedRolesReceiveSessions() throws Exception {
        insertMember(1, "demo-operator@example.com", "OPERATOR");
        insertMember(2, "demo-member@example.com", "MEMBER");
        insertMember(3, "former-demo-member@example.com", "MEMBER");

        Client operator = csrfClient();
        String anonymousId = operator.session().getId();
        mvc.perform(post("/auth/demo-login").session(operator.session()).header("X-CSRF-TOKEN", operator.token())
                        .contentType("application/json").content(json.writeValueAsString(Map.of("account", "OPERATOR"))))
                .andExpect(status().isNoContent())
                .andExpect(authenticated().withUsername("demo-operator@example.com"));
        assertThat(operator.session().getId()).isNotEqualTo(anonymousId);
        mvc.perform(get("/operator/products").session(operator.session())).andExpect(status().isOk());
        mvc.perform(get("/admin/operator-applications").session(operator.session())).andExpect(status().isForbidden());

        Client member = csrfClient();
        mvc.perform(post("/auth/demo-login").session(member.session()).header("X-CSRF-TOKEN", member.token())
                        .contentType("application/json").content(json.writeValueAsString(Map.of("account", "MEMBER"))))
                .andExpect(status().isNoContent())
                .andExpect(authenticated().withUsername("demo-member@example.com"));
        mvc.perform(get("/me/points").session(member.session())).andExpect(status().isOk());
        mvc.perform(get("/operator/products").session(member.session())).andExpect(status().isForbidden());

        Client invalid = csrfClient();
        mvc.perform(post("/auth/demo-login").session(invalid.session()).header("X-CSRF-TOKEN", invalid.token())
                        .contentType("application/json").content("{\"account\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/demo-login").session(invalid.session()).header("X-CSRF-TOKEN", invalid.token())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/demo-login").session(csrfClient().session())
                        .contentType("application/json").content("{\"account\":\"MEMBER\"}"))
                .andExpect(status().isForbidden());

        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE id = 2");
        Client wrongRole = csrfClient();
        mvc.perform(post("/auth/demo-login").session(wrongRole.session()).header("X-CSRF-TOKEN", wrongRole.token())
                        .contentType("application/json").content("{\"account\":\"MEMBER\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEMO_LOGIN_UNAVAILABLE"));
    }

    private void insertMember(long id, String email, String role) {
        jdbc.update("INSERT INTO members (id, email, password_hash, role, point_balance, reserved_points, "
                        + "created_at, updated_at) VALUES (?, ?, '{noop}unused', ?, 0, 0, NOW(6), NOW(6))",
                id, email, role);
    }

    private Client csrfClient() throws Exception {
        MvcResult result = mvc.perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        return new Client((MockHttpSession) result.getRequest().getSession(false),
                json.readTree(result.getResponse().getContentAsString()).get("token").asText());
    }

    private record Client(MockHttpSession session, String token) {
    }
}
