package com.gonggugonggu.auth.service;

import com.gonggugonggu.auth.dto.DemoLoginRequest;
import com.gonggugonggu.auth.exception.DemoLoginUnavailableException;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.domain.MemberRole;
import com.gonggugonggu.member.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

@Service
public class DemoLoginService {
    private final MemberRepository members;
    private final boolean enabled;

    public DemoLoginService(MemberRepository members, @Value("${app.demo-login.enabled:false}") boolean enabled) {
        this.members = members;
        this.enabled = enabled;
    }

    public Authentication authenticate(DemoLoginRequest.Account account) {
        if (!enabled) throw new DemoLoginUnavailableException();

        long id = account == DemoLoginRequest.Account.OPERATOR ? 1L : 3L;
        MemberRole role = account == DemoLoginRequest.Account.OPERATOR ? MemberRole.OPERATOR : MemberRole.MEMBER;
        Member member = members.findById(id)
                .filter(candidate -> candidate.getRole() == role)
                .orElseThrow(DemoLoginUnavailableException::new);
        UserDetails principal = User.withUsername(member.getEmail())
                .password(member.getPasswordHash())
                .roles(role.name())
                .build();
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }
}
