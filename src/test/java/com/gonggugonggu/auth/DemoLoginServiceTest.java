package com.gonggugonggu.auth;

import com.gonggugonggu.auth.dto.DemoLoginRequest;
import com.gonggugonggu.auth.exception.DemoLoginUnavailableException;
import com.gonggugonggu.auth.service.DemoLoginService;
import com.gonggugonggu.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class DemoLoginServiceTest {
    @Test
    void disabledDemoLoginDoesNotReadAccounts() {
        MemberRepository members = mock(MemberRepository.class);
        DemoLoginService service = new DemoLoginService(members, false);

        assertThatThrownBy(() -> service.authenticate(DemoLoginRequest.Account.OPERATOR))
                .isInstanceOf(DemoLoginUnavailableException.class);
        verifyNoInteractions(members);
    }
}
