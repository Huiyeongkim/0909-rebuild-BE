package com.gonggugonggu.groupbuy.service;

import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.order.service.OrderCancellationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class GroupBuyClosingScheduler {
    private static final Logger log = LoggerFactory.getLogger(GroupBuyClosingScheduler.class);
    private final GroupBuyRepository groupBuys;
    private final OrderRepository orders;
    private final GroupBuyClosingService closing;
    private final OrderCancellationService cancellation;

    public GroupBuyClosingScheduler(GroupBuyRepository groupBuys, OrderRepository orders,
                                    GroupBuyClosingService closing, OrderCancellationService cancellation) {
        this.groupBuys = groupBuys;
        this.orders = orders;
        this.closing = closing;
        this.cancellation = cancellation;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Seoul")
    public void closeDueGroupBuys() {
        Instant now = Instant.now();
        for (Long id : groupBuys.findDueIds(GroupBuyStatus.OPEN, now, PageRequest.of(0, 100))) {
            try {
                closing.process(id, now);
            } catch (RuntimeException exception) {
                log.warn("공동구매 {} 마감 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
    }

    @Scheduled(initialDelayString = "${app.group-buys.close-initial-delay-ms:30000}",
            fixedDelayString = "${app.group-buys.close-scan-ms:30000}")
    public void processClosingGroupBuys() {
        Instant now = Instant.now();
        for (Long id : groupBuys.findIdsByStatus(GroupBuyStatus.CLOSING, PageRequest.of(0, 100))) {
            try {
                closing.process(id, now);
            } catch (RuntimeException exception) {
                log.warn("공동구매 {} 성립 판정 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
        for (Long id : orders.findIdsByGroupBuyStatusAndOrderStatus(GroupBuyStatus.FAILED,
                OrderStatus.PAID, PageRequest.of(0, 100))) {
            try {
                cancellation.cancelFailed(id);
            } catch (RuntimeException exception) {
                log.warn("실패 공동구매 주문 {} 취소 접수 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
    }
}
