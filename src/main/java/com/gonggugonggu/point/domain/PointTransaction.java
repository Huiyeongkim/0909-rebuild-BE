package com.gonggugonggu.point.domain;

import com.gonggugonggu.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "point_transactions")
public class PointTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "event_key", nullable = false, length = 100, unique = true)
    private String eventKey;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(nullable = false)
    private long amount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PointTransaction() {
    }

    private PointTransaction(Member member, String eventKey, String type, long amount, Instant createdAt) {
        this.member = member;
        this.eventKey = eventKey;
        this.type = type;
        this.amount = amount;
        this.createdAt = createdAt;
    }

    public static PointTransaction signupBonus(Member member, long amount, Instant createdAt) {
        if (member.getId() == null || amount <= 0) {
            throw new IllegalArgumentException("저장된 회원에게 양수 포인트만 지급할 수 있습니다.");
        }
        return new PointTransaction(member, "signup-bonus:" + member.getId(), "SIGNUP_BONUS", amount, createdAt);
    }
}
