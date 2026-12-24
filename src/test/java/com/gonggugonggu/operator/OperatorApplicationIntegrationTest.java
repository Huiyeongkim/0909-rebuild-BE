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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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

    @Test
    void rejectedMemberCanReapplyWhilePreviousDecisionRemains() throws Exception {
        String applicantEmail = "reapply-" + UUID.randomUUID() + "@example.com";
        Client applicant = signupAndLogin(applicantEmail);
        MvcResult first = mvc.perform(post("/operator-applications").session(applicant.session())
                        .header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isCreated()).andReturn();
        long firstId = json.readTree(first.getResponse().getContentAsString()).get("id").asLong();

        String adminEmail = "admin-" + UUID.randomUUID() + "@example.com";
        Client adminSignup = csrfClient();
        signup(adminSignup, adminEmail);
        jdbc.update("UPDATE members SET role = 'ADMIN' WHERE email = ?", adminEmail);
        Client admin = login(adminSignup, adminEmail);

        mvc.perform(post("/admin/operator-applications/{id}/rejection", firstId)
                        .session(applicant.session()).header("X-CSRF-TOKEN", applicant.token())
                        .contentType("application/json").content("{\"reason\":\"정보 보완 필요\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/operator-applications/{id}/rejection", firstId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token())
                        .contentType("application/json").content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/admin/operator-applications/{id}/rejection", firstId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token())
                        .contentType("application/json").content(json.writeValueAsString(Map.of("reason", "x".repeat(501)))))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/admin/operator-applications/{id}/rejection", firstId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token())
                        .contentType("application/json").content("{\"reason\":\"  정보 보완 필요  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("정보 보완 필요"));
        mvc.perform(post("/admin/operator-applications/{id}/rejection", firstId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token())
                        .contentType("application/json").content("{\"reason\":\"다시 반려\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPERATOR_APPLICATION_NOT_PENDING"));
        mvc.perform(post("/admin/operator-applications/{id}/approval", firstId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPERATOR_APPLICATION_NOT_PENDING"));

        MvcResult second = mvc.perform(post("/operator-applications").session(applicant.session())
                        .header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long secondId = json.readTree(second.getResponse().getContentAsString()).get("id").asLong();
        assertThat(secondId).isNotEqualTo(firstId);

        mvc.perform(get("/operator-applications/me").session(applicant.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(secondId));
        mvc.perform(get("/operator-applications/me/history").session(applicant.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[1].id").value(firstId))
                .andExpect(jsonPath("$[1].rejectionReason").value("정보 보완 필요"));
        mvc.perform(get("/admin/operator-applications").session(admin.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[1].id").value(firstId));

        mvc.perform(post("/admin/operator-applications/{id}/approval", secondId)
                        .session(admin.session()).header("X-CSRF-TOKEN", admin.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post("/operator-applications").session(applicant.session())
                        .header("X-CSRF-TOKEN", applicant.token()))
                .andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operator_applications WHERE member_id = "
                + "(SELECT id FROM members WHERE email = ?)", Integer.class, applicantEmail)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '12' "
                + "AND success = 1", Integer.class)).isEqualTo(1);
    }

    @Test
    void concurrentReapplicationsCreateOnlyOnePendingApplication() throws Exception {
        String email = "concurrent-reapply-" + UUID.randomUUID() + "@example.com";
        Client first = signupAndLogin(email);
        mvc.perform(post("/operator-applications").session(first.session())
                        .header("X-CSRF-TOKEN", first.token()))
                .andExpect(status().isCreated());
        jdbc.update("UPDATE operator_applications SET status = 'REJECTED', rejection_reason = '보완 필요' "
                + "WHERE member_id = (SELECT id FROM members WHERE email = ?)", email);
        Client second = login(csrfClient(), email);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> firstRequest = () -> reapplyConcurrently(first, ready, start);
            Callable<Integer> secondRequest = () -> reapplyConcurrently(second, ready, start);
            Future<Integer> firstResult = executor.submit(firstRequest);
            Future<Integer> secondResult = executor.submit(secondRequest);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(firstResult.get(30, TimeUnit.SECONDS), secondResult.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operator_applications WHERE member_id = "
                    + "(SELECT id FROM members WHERE email = ?)", Integer.class, email)).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    private int reapplyConcurrently(Client client, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await(10, TimeUnit.SECONDS);
        return mvc.perform(post("/operator-applications").session(client.session())
                        .header("X-CSRF-TOKEN", client.token()))
                .andReturn().getResponse().getStatus();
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
