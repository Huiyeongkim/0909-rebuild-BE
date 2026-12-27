package com.gonggugonggu.groupbuy.service;

import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class GroupBuyOpeningScheduler {
    private static final Logger log = LoggerFactory.getLogger(GroupBuyOpeningScheduler.class);
    private final GroupBuyRepository groupBuys;
    private final GroupBuyService service;

    public GroupBuyOpeningScheduler(GroupBuyRepository groupBuys, GroupBuyService service) {
        this.groupBuys = groupBuys;
        this.service = service;
    }

    @Scheduled(initialDelayString = "${app.group-buys.open-initial-delay-ms:30000}",
            fixedDelayString = "${app.group-buys.open-scan-ms:30000}")
    public void openDueGroupBuys() {
        Instant now = Instant.now();
        for (Long id : groupBuys.findDueStartIds(GroupBuyStatus.SCHEDULED, now, PageRequest.of(0, 100))) {
            try {
                service.openScheduled(id, now);
            } catch (RuntimeException exception) {
                log.warn("공동구매 {} 예약 시작 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
    }
}
