package com.gonggugonggu.auth.service;

import com.gonggugonggu.auth.exception.DuplicateEmailException;
import com.gonggugonggu.auth.exception.InvalidPasswordException;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.point.repository.PointTransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SignupServiceTest {
    private final MemberRepository members = mock(MemberRepository.class);
    private final PointTransactionRepository transactions = mock(PointTransactionRepository.class);
    private final SignupService service = new SignupService(
            members, transactions, PasswordEncoderFactories.createDelegatingPasswordEncoder(), 3000);

    @Test
    void normalizesEmailAndStoresHashedPasswordWithSignupPoints() {
        when(members.saveAndFlush(any(Member.class))).thenAnswer(invocation -> {
            Member member = invocation.getArgument(0);
            ReflectionTestUtils.setField(member, "id", 1L);
            return member;
        });

        Member member = service.signup("  USER@Example.com  ", "password123");

        assertThat(member.getEmail()).isEqualTo("user@example.com");
        assertThat(member.getPasswordHash()).isNotEqualTo("password123");
        assertThat(member.getPointBalance()).isEqualTo(3000);
        verify(members).existsByEmail("user@example.com");
        verify(transactions).save(any());
    }

    @Test
    void rejectsDuplicateEmail() {
        when(members.existsByEmail(eq("user@example.com"))).thenReturn(true);

        assertThatThrownBy(() -> service.signup("USER@example.com", "password123"))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void rejectsPasswordLongerThanBcryptLimitInBytes() {
        assertThatThrownBy(() -> service.signup("user@example.com", "가".repeat(25)))
                .isInstanceOf(InvalidPasswordException.class);
    }
}
