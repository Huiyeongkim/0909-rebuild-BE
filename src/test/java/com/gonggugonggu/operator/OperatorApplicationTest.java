package com.gonggugonggu.operator;

import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.domain.MemberRole;
import com.gonggugonggu.operator.domain.OperatorApplication;
import com.gonggugonggu.operator.domain.OperatorApplicationStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OperatorApplicationTest {
    @Test
    void pendingApplicationCanBeApprovedOnce() {
        Member member = Member.register("member@example.com", "hashed-password");
        OperatorApplication application = OperatorApplication.apply(member);

        assertThat(application.getStatus()).isEqualTo(OperatorApplicationStatus.PENDING);
        member.approveOperator();
        application.approve();

        assertThat(member.getRole()).isEqualTo(MemberRole.OPERATOR);
        assertThat(application.getStatus()).isEqualTo(OperatorApplicationStatus.APPROVED);
        assertThatThrownBy(application::approve).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(member::approveOperator).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> OperatorApplication.apply(member)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectionRequiresReasonAndCannotBeDecidedTwice() {
        Member member = Member.register("member@example.com", "hashed-password");
        OperatorApplication application = OperatorApplication.apply(member);

        assertThatThrownBy(() -> application.reject(" ")).isInstanceOf(IllegalArgumentException.class);
        application.reject("  정보 보완 필요  ");

        assertThat(application.getStatus()).isEqualTo(OperatorApplicationStatus.REJECTED);
        assertThat(application.getRejectionReason()).isEqualTo("정보 보완 필요");
        assertThatThrownBy(application::approve).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> application.reject("다시 반려")).isInstanceOf(IllegalStateException.class);
    }
}
