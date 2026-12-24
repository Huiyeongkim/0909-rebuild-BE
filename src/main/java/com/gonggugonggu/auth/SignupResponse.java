package com.gonggugonggu.auth;

import com.gonggugonggu.member.Member;

public record SignupResponse(long id, String email, long signupPoints) {
    public static SignupResponse from(Member member) {
        return new SignupResponse(member.getId(), member.getEmail(), member.getPointBalance());
    }
}
