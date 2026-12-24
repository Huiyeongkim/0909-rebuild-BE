package com.gonggugonggu.member.domain;

import com.gonggugonggu.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "members")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseEntity {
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

    @Column(name = "reserved_points", nullable = false)
    private long reservedPoints;

    private Member(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = MemberRole.MEMBER;
    }

    public static Member register(String email, String passwordHash) {
        return new Member(email, passwordHash);
    }

    public void creditSignupPoints(long amount) {
        if (amount <= 0 || pointBalance != 0) {
            throw new IllegalStateException("가입 포인트는 한 번만 지급할 수 있습니다.");
        }
        pointBalance = Math.addExact(pointBalance, amount);
    }

    public void reservePoints(long amount) {
        if (amount < 0 || amount > Math.max(0, pointBalance - reservedPoints)) {
            throw new IllegalStateException("사용 가능한 포인트가 부족합니다.");
        }
        reservedPoints = Math.addExact(reservedPoints, amount);
    }

    public void confirmReservedPoints(long amount) {
        if (amount < 0 || amount > reservedPoints) {
            throw new IllegalStateException("확보 포인트가 올바르지 않습니다.");
        }
        reservedPoints -= amount;
        pointBalance -= amount;
    }

    public void releaseReservedPoints(long amount) {
        if (amount < 0 || amount > reservedPoints) {
            throw new IllegalStateException("확보 포인트가 올바르지 않습니다.");
        }
        reservedPoints -= amount;
    }

    public void refundPoints(long amount) {
        if (amount < 0) throw new IllegalArgumentException("복원 포인트가 올바르지 않습니다.");
        pointBalance = Math.addExact(pointBalance, amount);
    }

    public void creditPurchasePoints(long amount) {
        if (amount <= 0) throw new IllegalArgumentException("구매 적립 포인트가 올바르지 않습니다.");
        pointBalance = Math.addExact(pointBalance, amount);
    }

    public void revokePurchasePoints(long amount) {
        if (amount <= 0) throw new IllegalArgumentException("회수 포인트가 올바르지 않습니다.");
        pointBalance = Math.subtractExact(pointBalance, amount);
    }

    public void approveOperator() {
        if (role != MemberRole.MEMBER) {
            throw new IllegalStateException("일반 회원만 운영자로 승인할 수 있습니다.");
        }
        role = MemberRole.OPERATOR;
    }
}
