package com.gonggugonggu.operator.dto;

import com.gonggugonggu.operator.domain.OperatorApplication;
import com.gonggugonggu.operator.domain.OperatorApplicationStatus;

import java.time.Instant;

public record OperatorApplicationResponse(Long id, Long memberId, String memberEmail,
                                          OperatorApplicationStatus status, String rejectionReason,
                                          Instant createdAt, Instant updatedAt) {
    public static OperatorApplicationResponse from(OperatorApplication application) {
        return new OperatorApplicationResponse(application.getId(), application.getMember().getId(),
                application.getMember().getEmail(), application.getStatus(), application.getRejectionReason(),
                application.getCreatedAt(), application.getUpdatedAt());
    }
}
