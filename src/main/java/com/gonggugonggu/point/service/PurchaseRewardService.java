package com.gonggugonggu.point.service;

import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.ShipmentStatus;
import com.gonggugonggu.point.domain.PointTransaction;
import com.gonggugonggu.point.repository.PointTransactionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;

@Service
public class PurchaseRewardService {
    private final MemberRepository members;
    private final PointTransactionRepository points;
    private final int rateBps;

    public PurchaseRewardService(MemberRepository members, PointTransactionRepository points,
                                 @Value("${app.points.purchase-reward-rate-bps}") int rateBps) {
        if (rateBps < 0 || rateBps > 10_000) {
            throw new IllegalArgumentException("구매 포인트 적립률은 0~100%여야 합니다.");
        }
        this.members = members;
        this.points = points;
        this.rateBps = rateBps;
    }

    @Transactional
    public void credit(Order order) {
        if (order.getStatus() != OrderStatus.PAID || order.getShipmentStatus() != ShipmentStatus.DELIVERED) {
            throw new IllegalStateException("배송 완료된 결제 주문만 적립할 수 있습니다.");
        }
        long reward = BigInteger.valueOf(order.getTossAmount())
                .multiply(BigInteger.valueOf(rateBps))
                .divide(BigInteger.valueOf(10_000))
                .longValueExact();
        if (reward == 0) return;
        Member member = members.findWithLockByEmail(order.getMember().getEmail()).orElseThrow();
        member.creditPurchasePoints(reward);
        points.save(PointTransaction.purchaseReward(member, order.getId(), reward));
    }
}
