package com.gonggugonggu.groupbuy.service;

import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class GroupBuyOpeningScheduler {
    private static final Logger log = LoggerFactory.getLogger(GroupBuyOpeningScheduler.class);
    private final GroupBuyRepository groupBuys;
    private final GroupBuyService service;

    public GroupBuyOpeningScheduler(GroupBuyRepository groupBuys, GroupBuyService service) {
        this.groupBuys = groupBuys;
        this.service = service;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Seoul")
    public void openDueGroupBuys() {
        Instant now = Instant.now();
        long afterId = 0;
        while (true) {
            List<Long> ids = groupBuys.findDueStartIdsAfter(
                    GroupBuyStatus.SCHEDULED, now, afterId, PageRequest.of(0, 100));
            if (ids.isEmpty()) return;
            for (Long id : ids) {
                try {
                    service.openScheduled(id, now);
                } catch (RuntimeException exception) {
                    log.warn("공동구매 {} 예약 시작 실패: {}", id, exception.getClass().getSimpleName());
                }
            }
            // Failed rows remain scheduled; advance past them and retry on the next hourly run.
            afterId = ids.getLast();
        }
    }
}
