package com.gonggugonggu.operator.domain;

import com.gonggugonggu.common.entity.BaseEntity;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.domain.MemberRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "operator_applications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OperatorApplication extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OperatorApplicationStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    private OperatorApplication(Member member) {
        this.member = member;
        this.status = OperatorApplicationStatus.PENDING;
    }

    public static OperatorApplication apply(Member member) {
        if (member.getRole() != MemberRole.MEMBER) {
            throw new IllegalStateException("일반 회원만 운영자 자격을 신청할 수 있습니다.");
        }
        return new OperatorApplication(member);
    }

    public void approve() {
        if (status != OperatorApplicationStatus.PENDING) {
            throw new IllegalStateException("대기 중인 신청만 승인할 수 있습니다.");
        }
        status = OperatorApplicationStatus.APPROVED;
    }

    public void reject(String reason) {
        if (status != OperatorApplicationStatus.PENDING) {
            throw new IllegalStateException("대기 중인 신청만 반려할 수 있습니다.");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new IllegalArgumentException("반려 사유는 1~500자로 입력해야 합니다.");
        }
        status = OperatorApplicationStatus.REJECTED;
        rejectionReason = reason.trim();
    }
}
