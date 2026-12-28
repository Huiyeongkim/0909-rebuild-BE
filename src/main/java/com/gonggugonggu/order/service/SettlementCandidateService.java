package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.order.dto.RefundExclusionResponse;
import com.gonggugonggu.order.dto.SettlementCandidateResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class SettlementCandidateService {
    private static final long RETURN_WINDOW_SECONDS = 14L * 24 * 60 * 60;

    private final GroupBuyRepository groupBuys;
    private final OrderRepository orders;

    public SettlementCandidateService(GroupBuyRepository groupBuys, OrderRepository orders) {
        this.groupBuys = groupBuys;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public Page<SettlementCandidateResponse> list(String email, Long groupBuyId, int page, int size) {
        validateRequest(email, groupBuyId, page, size);
        Instant cutoff = Instant.now().minusSeconds(RETURN_WINDOW_SECONDS);
        PageRequest pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("deliveredAt"), Sort.Order.desc("id")));
        return orders.findSettlementCandidates(email, groupBuyId, cutoff, pageable)
                .map(SettlementCandidateResponse::from);
    }

    @Transactional(readOnly = true)
    public Page<RefundExclusionResponse> listRefundExclusions(String email, Long groupBuyId, int page, int size) {
        validateRequest(email, groupBuyId, page, size);
        PageRequest pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("cancellationCompletedAt"), Sort.Order.desc("id")));
        return orders.findRefundExclusions(email, groupBuyId, pageable)
                .map(RefundExclusionResponse::from);
    }

    private void validateRequest(String email, Long groupBuyId, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("페이지 조건이 올바르지 않습니다.");
        }
        if (groupBuyId != null) groupBuys.findByIdAndProductOwnerEmail(groupBuyId, email)
                .orElseThrow(GroupBuyNotFoundException::new);
    }
}
