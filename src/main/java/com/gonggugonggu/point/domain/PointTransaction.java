package com.gonggugonggu.point.domain;

import com.gonggugonggu.common.entity.BaseEntity;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "point_transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointTransaction extends BaseEntity {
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

    private PointTransaction(Member member, String eventKey, String type, long amount) {
        this.member = member;
        this.eventKey = eventKey;
        this.type = type;
        this.amount = amount;
    }

    public static PointTransaction signupBonus(Member member, long amount) {
        if (member.getId() == null || amount <= 0) {
            throw new IllegalArgumentException("저장된 회원에게 양수 포인트만 지급할 수 있습니다.");
        }
        return new PointTransaction(member, "signup-bonus:" + member.getId(), "SIGNUP_BONUS", amount);
    }

    public static PointTransaction orderSpend(Member member, Long orderId, long amount) {
        if (orderId == null || amount <= 0) {
            throw new IllegalArgumentException("포인트 사용 금액이 올바르지 않습니다.");
        }
        return new PointTransaction(member, "order-spend:" + orderId, "ORDER_SPEND", -amount);
    }

    public static PointTransaction orderRefund(Member member, Long orderId, long amount) {
        if (orderId == null || amount <= 0) {
            throw new IllegalArgumentException("포인트 복원 금액이 올바르지 않습니다.");
        }
        return new PointTransaction(member, "order-refund:" + orderId, "ORDER_REFUND", amount);
    }

    public static PointTransaction purchaseRewardReversal(Member member, Long orderId, long amount) {
        if (orderId == null || amount <= 0) {
            throw new IllegalArgumentException("구매 적립 회수 금액이 올바르지 않습니다.");
        }
        return new PointTransaction(member, "purchase-reward-reversal:" + orderId,
                "PURCHASE_REWARD_REVERSAL", -amount);
    }

    public static PointTransaction purchaseReward(Member member, Long orderId, long amount) {
        if (orderId == null || amount <= 0) {
            throw new IllegalArgumentException("구매 적립 금액이 올바르지 않습니다.");
        }
        return new PointTransaction(member, "purchase-reward:" + orderId, "PURCHASE_REWARD", amount);
    }
}
