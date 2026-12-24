package com.gonggugonggu.auth.dto;

import com.gonggugonggu.member.domain.Member;

public record SignupResponse(long id, String email, long signupPoints) {
    public static SignupResponse from(Member member) {
        return new SignupResponse(member.getId(), member.getEmail(), member.getPointBalance());
    }
}
