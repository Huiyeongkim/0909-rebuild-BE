package com.gonggugonggu.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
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
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthFlowIntegrationTest {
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

    @Autowired
    MemberRepository members;

    @Test
    void signupAppliesMigrationAndAwardsPointsOnlyOnce() throws Exception {
        Client client = csrfClient();
        String email = "user-" + UUID.randomUUID() + "@example.com";

        mvc.perform(post("/auth/signup").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email.toUpperCase(), "password", "password123"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.signupPoints").value(3000));

        mvc.perform(post("/auth/signup").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));

        assertThat(jdbc.queryForObject("SELECT point_balance FROM members WHERE email = ?", Long.class, email))
                .isEqualTo(3000L);
        assertThat(jdbc.queryForObject("SELECT password_hash FROM members WHERE email = ?", String.class, email))
                .startsWith("{bcrypt}").doesNotContain("password123");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE member_id = "
                + "(SELECT id FROM members WHERE email = ?)", Integer.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' "
                + "AND success = 1", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '2' "
                + "AND success = 1", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM members WHERE email = ? AND created_at IS NOT NULL "
                + "AND updated_at IS NOT NULL", Integer.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE member_id = "
                + "(SELECT id FROM members WHERE email = ?) AND created_at IS NOT NULL "
                + "AND updated_at IS NOT NULL", Integer.class, email)).isEqualTo(1);
    }

    @Test
    @Transactional
    void baseEntityUpdatesTimestampWhenMemberChanges() throws InterruptedException {
        Member member = members.saveAndFlush(Member.register(
                "timestamp-" + UUID.randomUUID() + "@example.com", "test-hash"));
        Instant createdAt = member.getCreatedAt();
        Instant firstUpdatedAt = member.getUpdatedAt();
        assertThat(createdAt).isNotNull();
        assertThat(firstUpdatedAt).isNotNull();

        Thread.sleep(5);
        member.creditSignupPoints(1);
        members.flush();

        assertThat(member.getCreatedAt()).isEqualTo(createdAt);
        assertThat(member.getUpdatedAt()).isAfter(firstUpdatedAt);
    }

    @Test
    void loginPersistsSessionAndLogoutInvalidatesIt() throws Exception {
        Client client = csrfClient();
        String email = "user-" + UUID.randomUUID() + "@example.com";
        signup(client, email);
        String anonymousSessionId = client.session().getId();

        mvc.perform(post("/auth/login").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isNoContent())
                .andExpect(authenticated());
        assertThat(client.session().getId()).isNotEqualTo(anonymousSessionId);
        mvc.perform(get("/auth/me").session(client.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MEMBER"));

        MvcResult refreshed = mvc.perform(get("/auth/csrf").session(client.session()))
                .andExpect(status().isOk())
                .andExpect(authenticated())
                .andReturn();
        String freshToken = json.readTree(refreshed.getResponse().getContentAsString()).get("token").asText();

        mvc.perform(post("/auth/logout").session(client.session()).header("X-CSRF-TOKEN", freshToken))
                .andExpect(status().isNoContent());
        assertThat(client.session().isInvalid()).isTrue();
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/me/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(unauthenticated());
    }

    @Test
    void rejectsBadCredentialsAndMissingCsrfToken() throws Exception {
        Client client = csrfClient();
        String email = "user-" + UUID.randomUUID() + "@example.com";
        signup(client, email);

        mvc.perform(post("/auth/login").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        mvc.perform(post("/auth/login").session(client.session())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isForbidden());

        mvc.perform(post("/auth/signup").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", "invalid", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mvc.perform(post("/auth/login").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void sessionRoleChangesOnlyAfterLoginAgain() throws Exception {
        Client client = csrfClient();
        String email = "session-" + UUID.randomUUID() + "@example.com";
        signup(client, email);
        mvc.perform(post("/auth/login").session(client.session()).header("X-CSRF-TOKEN", client.token())
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isNoContent());
        jdbc.update("UPDATE members SET role = 'OPERATOR' WHERE email = ?", email);
        mvc.perform(get("/auth/me").session(client.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MEMBER"));
        String freshToken = json.readTree(mvc.perform(get("/auth/csrf").session(client.session()))
                .andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(post("/auth/login").session(client.session()).header("X-CSRF-TOKEN", freshToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/auth/me").session(client.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("OPERATOR"));
    }

    private void signup(Client client, String email) throws Exception {
        mvc.perform(post("/auth/signup").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isCreated());
    }

    private Client csrfClient() throws Exception {
        MvcResult result = mvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false), body.get("token").asText());
    }

    private record Client(MockHttpSession session, String token) {
    }
}
