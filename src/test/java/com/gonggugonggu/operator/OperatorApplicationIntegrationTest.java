package com.gonggugonggu.operator;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OperatorApplicationIntegrationTest {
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
    void memberAppliesOnceAndAdminApprovesOnce() throws Exception {
        String applicantEmail = "applicant-" + UUID.randomUUID() + "@example.com";
        Client applicant = signupAndLogin(applicantEmail);

        mvc.perform(get("/operator-applications/me").session(applicant.session()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("OPERATOR_APPLICATION_NOT_FOUND"));

        MvcResult applied = mvc.perform(post("/operator-applications").session(applicant.session())
                        .header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.memberEmail").value(applicantEmail))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.updatedAt").exists())
                .andReturn();
        long applicationId = json.readTree(applied.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/operator-applications").session(applicant.session())
                        .header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPERATOR_APPLICATION_ALREADY_EXISTS"));
        mvc.perform(get("/operator-applications/me").session(applicant.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(applicationId));
        Client otherMember = signupAndLogin("other-" + UUID.randomUUID() + "@example.com");
        mvc.perform(get("/operator-applications/me").session(otherMember.session()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/admin/operator-applications").session(applicant.session()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/operator-applications/{id}/approval", applicationId)
                        .session(applicant.session()).header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isForbidden());

        String adminEmail = "admin-" + UUID.randomUUID() + "@example.com";
        Client adminSignup = csrfClient();
        signup(adminSignup, adminEmail);
        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE email = ?", adminEmail);
        Client admin = login(adminSignup, adminEmail);

        mvc.perform(get("/admin/operator-applications").session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(applicationId))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
        mvc.perform(post("/admin/operator-applications/{id}/approval", applicationId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post("/admin/operator-applications/{id}/approval", applicationId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPERATOR_APPLICATION_ALREADY_APPROVED"));
        mvc.perform(post("/admin/operator-applications/{id}/approval", Long.MAX_VALUE)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/admin/operator-applications/not-a-number/approval")
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/operator-applications/me").session(applicant.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        assertThat(jdbc.queryForObject("SELECT role FROM members WHERE email = ?", String.class, applicantEmail))
                .isEqualTo("OPERATOR");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operator_applications WHERE member_id = "
                + "(SELECT id FROM members WHERE email = ?)", Integer.class, applicantEmail)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '3' "
                + "AND success = 1", Integer.class)).isEqualTo(1);

        Client refreshedApplicant = login(csrfClient(), applicantEmail);
        mvc.perform(get("/operator-applications/me").session(refreshedApplicant.session()))
                .andExpect(status().isOk())
                .andExpect(authenticated().withRoles("OPERATOR"));
    }

    @Test
    void rejectsUnauthenticatedAndMissingCsrfRequests() throws Exception {
        mvc.perform(get("/operator-applications/me"))
                .andExpect(status().isUnauthorized());
        Client anonymous = csrfClient();
        mvc.perform(post("/operator-applications").session(anonymous.session())
                        .header("X-CSRF-TOKEN", anonymous.token()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/operator-applications")).andExpect(status().isUnauthorized());

        Client member = signupAndLogin("csrf-" + UUID.randomUUID() + "@example.com");
        mvc.perform(post("/operator-applications").session(member.session()))
                .andExpect(status().isForbidden());
    }

    @Test
    void changedMemberRoleDoesNotPartiallyApproveApplication() throws Exception {
        String applicantEmail = "changed-" + UUID.randomUUID() + "@example.com";
        Client applicant = signupAndLogin(applicantEmail);
        MvcResult applied = mvc.perform(post("/operator-applications").session(applicant.session())
                        .header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isCreated()).andReturn();
        long applicationId = json.readTree(applied.getResponse().getContentAsString()).get("id").asLong();
        jdbc.update("UPDATE members SET role = 'OPERATOR' WHERE email = ?", applicantEmail);

        String adminEmail = "admin-" + UUID.randomUUID() + "@example.com";
        Client adminSignup = csrfClient();
        signup(adminSignup, adminEmail);
        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE email = ?", adminEmail);
        Client admin = login(adminSignup, adminEmail);

        mvc.perform(post("/admin/operator-applications/{id}/approval", applicationId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPERATOR_APPLICATION_NOT_ALLOWED"));
        assertThat(jdbc.queryForObject("SELECT status FROM operator_applications WHERE id = ?",
                String.class, applicationId)).isEqualTo("PENDING");
    }

    private Client signupAndLogin(String email) throws Exception {
        Client anonymous = csrfClient();
        signup(anonymous, email);
        return login(anonymous, email);
    }

    private void signup(Client client, String email) throws Exception {
        mvc.perform(post("/auth/signup").session(client.session()).header("X-CSRF-TOKEN", client.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isCreated());
    }

    private Client login(Client anonymous, String email) throws Exception {
        mvc.perform(post("/auth/login").session(anonymous.session()).header("X-CSRF-TOKEN", anonymous.token())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", email, "password", "password123"))))
                .andExpect(status().isNoContent());
        MvcResult csrf = mvc.perform(get("/auth/csrf").session(anonymous.session()))
                .andExpect(status().isOk()).andReturn();
        String token = json.readTree(csrf.getResponse().getContentAsString()).get("token").asText();
        return new Client(anonymous.session(), token);
    }

    private Client csrfClient() throws Exception {
        MvcResult result = mvc.perform(get("/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false), body.get("token").asText());
    }

    private record Client(MockHttpSession session, String token) {
    }
}
