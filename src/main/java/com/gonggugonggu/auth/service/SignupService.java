package com.gonggugonggu.auth.service;

import com.gonggugonggu.auth.exception.DuplicateEmailException;
import com.gonggugonggu.auth.exception.InvalidPasswordException;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.point.domain.PointTransaction;
import com.gonggugonggu.point.repository.PointTransactionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;

@Service
public class SignupService {
    private final MemberRepository members;
    private final PointTransactionRepository pointTransactions;
    private final PasswordEncoder passwordEncoder;
    private final long signupBonus;

    public SignupService(MemberRepository members, PointTransactionRepository pointTransactions,
                         PasswordEncoder passwordEncoder, @Value("${app.points.signup-bonus}") long signupBonus) {
        if (signupBonus <= 0) {
            throw new IllegalArgumentException("가입 포인트는 양수여야 합니다.");
        }
        this.members = members;
        this.pointTransactions = pointTransactions;
        this.passwordEncoder = passwordEncoder;
        this.signupBonus = signupBonus;
    }

    @Transactional
    public Member signup(String email, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidPasswordException();
        }
        if (members.existsByEmail(normalizedEmail)) {
            throw new DuplicateEmailException();
        }

        Instant now = Instant.now();
        Member member = Member.register(normalizedEmail, passwordEncoder.encode(rawPassword), now);
        try {
            members.saveAndFlush(member);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateEmailException();
        }
        member.creditSignupPoints(signupBonus);
        pointTransactions.save(PointTransaction.signupBonus(member, signupBonus, now));
        return member;
    }
}
