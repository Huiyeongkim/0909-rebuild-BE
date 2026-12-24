package com.gonggugonggu.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "members")
public class Member {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 320, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberRole role;

    @Column(name = "point_balance", nullable = false)
    private long pointBalance;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Member() {
    }

    private Member(String email, String passwordHash, Instant createdAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = MemberRole.MEMBER;
        this.createdAt = createdAt;
    }

    public static Member register(String email, String passwordHash, Instant createdAt) {
        return new Member(email, passwordHash, createdAt);
    }

    public void creditSignupPoints(long amount) {
        if (amount <= 0 || pointBalance != 0) {
            throw new IllegalStateException("가입 포인트는 한 번만 지급할 수 있습니다.");
        }
        pointBalance = Math.addExact(pointBalance, amount);
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public MemberRole getRole() {
        return role;
    }

    public long getPointBalance() {
        return pointBalance;
    }
}
