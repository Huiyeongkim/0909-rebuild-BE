package com.gonggugonggu.order;

import com.gonggugonggu.order.domain.SettlementPreviewPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SettlementPreviewPolicyTest {
    @Test
    void feeIsFivePercentOfGrossWithWonRemainderDiscarded() {
        assertThat(SettlementPreviewPolicy.platformFee(1_001)).isEqualTo(50);
        assertThat(SettlementPreviewPolicy.estimatedSellerAmount(1_001)).isEqualTo(951);
        assertThat(SettlementPreviewPolicy.platformFee(0)).isZero();
    }
}
