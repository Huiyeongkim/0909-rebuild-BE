package com.gonggugonggu.auth;

import com.gonggugonggu.auth.config.PasswordConfig;
import com.gonggugonggu.auth.config.SecurityConfig;
import com.gonggugonggu.auth.controller.AuthController;
import com.gonggugonggu.auth.service.DemoLoginService;
import com.gonggugonggu.auth.service.SignupService;
import com.gonggugonggu.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, PasswordConfig.class})
class SessionControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean SignupService signup;
    @MockitoBean DemoLoginService demoLogin;
    @MockitoBean MemberRepository members;

    @Test
    void unauthenticatedSessionReturns401() throws Exception {
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"MEMBER", "OPERATOR", "ADMIN"})
    void returnsOnlyCurrentSessionRoleWithoutDatabaseLookup(String role) throws Exception {
        mvc.perform(get("/auth/me").with(user("session@example.com").roles(role)))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"role\":\"" + role + "\"}", true))
                .andExpect(header().string("Cache-Control", "no-store"));
        verifyNoInteractions(members, signup, demoLogin);
    }
}
