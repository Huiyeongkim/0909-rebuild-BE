package com.gonggugonggu.auth.dto;

import com.gonggugonggu.member.domain.MemberRole;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

import java.util.Arrays;

public record SessionResponse(MemberRole role) {
    public static SessionResponse from(Authentication authentication) {
        return Arrays.stream(MemberRole.values())
                .filter(role -> authentication.getAuthorities().stream()
                        .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role.name())))
                .findFirst().map(SessionResponse::new)
                .orElseThrow(() -> new AccessDeniedException("세션 역할을 확인할 수 없습니다."));
    }
}
