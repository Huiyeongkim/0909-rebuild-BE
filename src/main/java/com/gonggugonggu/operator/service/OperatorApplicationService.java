package com.gonggugonggu.operator.service;

import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.domain.MemberRole;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.operator.domain.OperatorApplication;
import com.gonggugonggu.operator.domain.OperatorApplicationStatus;
import com.gonggugonggu.operator.dto.OperatorApplicationResponse;
import com.gonggugonggu.operator.exception.OperatorApplicationConflictException;
import com.gonggugonggu.operator.exception.OperatorApplicationNotFoundException;
import com.gonggugonggu.operator.repository.OperatorApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OperatorApplicationService {
    private final OperatorApplicationRepository applications;
    private final MemberRepository members;

    public OperatorApplicationService(OperatorApplicationRepository applications, MemberRepository members) {
        this.applications = applications;
        this.members = members;
    }

    @Transactional
    public OperatorApplicationResponse apply(String email) {
        Member member = members.findWithLockByEmail(email).orElseThrow(OperatorApplicationNotFoundException::new);
        if (member.getRole() != MemberRole.MEMBER) {
            throw new OperatorApplicationConflictException(
                    "OPERATOR_APPLICATION_NOT_ALLOWED", "일반 회원만 운영자 자격을 신청할 수 있습니다.");
        }
        if (applications.findFirstByMemberIdOrderByCreatedAtDescIdDesc(member.getId())
                .filter(application -> application.getStatus() != OperatorApplicationStatus.REJECTED).isPresent()) {
            throw new OperatorApplicationConflictException(
                    "OPERATOR_APPLICATION_ALREADY_EXISTS", "대기 중이거나 승인된 신청이 있습니다.");
        }
        return OperatorApplicationResponse.from(applications.saveAndFlush(OperatorApplication.apply(member)));
    }

    @Transactional(readOnly = true)
    public OperatorApplicationResponse mine(String email) {
        return applications.findFirstByMemberEmailOrderByCreatedAtDescIdDesc(email)
                .map(OperatorApplicationResponse::from)
                .orElseThrow(OperatorApplicationNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public List<OperatorApplicationResponse> mineHistory(String email) {
        return applications.findAllByMemberEmailOrderByCreatedAtDescIdDesc(email).stream()
                .map(OperatorApplicationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OperatorApplicationResponse> list() {
        return applications.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(OperatorApplicationResponse::from)
                .toList();
    }

    @Transactional
    public OperatorApplicationResponse approve(Long applicationId) {
        OperatorApplication application = applications.findWithLockById(applicationId)
                .orElseThrow(OperatorApplicationNotFoundException::new);
        if (application.getStatus() != OperatorApplicationStatus.PENDING) {
            throw new OperatorApplicationConflictException(
                    application.getStatus() == OperatorApplicationStatus.APPROVED
                            ? "OPERATOR_APPLICATION_ALREADY_APPROVED" : "OPERATOR_APPLICATION_NOT_PENDING",
                    "대기 중인 신청만 승인할 수 있습니다.");
        }
        Member member = application.getMember();
        if (member.getRole() != MemberRole.MEMBER) {
            throw new OperatorApplicationConflictException(
                    "OPERATOR_APPLICATION_NOT_ALLOWED", "일반 회원만 운영자로 승인할 수 있습니다.");
        }
        member.approveOperator();
        application.approve();
        applications.flush();
        return OperatorApplicationResponse.from(application);
    }

    @Transactional
    public OperatorApplicationResponse reject(Long applicationId, String reason) {
        OperatorApplication application = applications.findWithLockById(applicationId)
                .orElseThrow(OperatorApplicationNotFoundException::new);
        if (application.getStatus() != OperatorApplicationStatus.PENDING) {
            throw new OperatorApplicationConflictException(
                    "OPERATOR_APPLICATION_NOT_PENDING", "대기 중인 신청만 반려할 수 있습니다.");
        }
        if (application.getMember().getRole() != MemberRole.MEMBER) {
            throw new OperatorApplicationConflictException(
                    "OPERATOR_APPLICATION_NOT_ALLOWED", "일반 회원의 신청만 반려할 수 있습니다.");
        }
        application.reject(reason);
        applications.flush();
        return OperatorApplicationResponse.from(application);
    }
}
