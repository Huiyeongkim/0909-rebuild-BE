package com.gonggugonggu.notification.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.notification.domain.OperatorNotification;
import com.gonggugonggu.notification.dto.NotificationPageResponse;
import com.gonggugonggu.notification.dto.NotificationResponse;
import com.gonggugonggu.notification.repository.OperatorNotificationRepository;
import com.gonggugonggu.order.domain.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class NotificationService {
    private final OperatorNotificationRepository notifications;

    public NotificationService(OperatorNotificationRepository notifications) {
        this.notifications = notifications;
    }

    public void paymentConfirmed(GroupBuy groupBuy, Order order, int previousPaidQuantity) {
        notifications.save(OperatorNotification.orderPaid(order));
        if (groupBuy != null && groupBuy.getStatus() == GroupBuyStatus.OPEN
                && previousPaidQuantity < groupBuy.getTargetQuantity()
                && groupBuy.getPaidQuantity() >= groupBuy.getTargetQuantity()
                && !notifications.existsByEventKey("TARGET_REACHED-" + groupBuy.getId())) {
            notifications.save(OperatorNotification.targetReached(groupBuy));
        }
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse listMine(String email, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("페이지 조건이 올바르지 않습니다.");
        }
        Page<NotificationResponse> result = notifications.findByRecipientEmail(email,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .map(NotificationResponse::from);
        return new NotificationPageResponse(result, notifications.countByRecipientEmailAndReadAtIsNull(email));
    }

    @Transactional
    public NotificationResponse markRead(String email, Long id) {
        OperatorNotification notification = notifications.findByIdAndRecipientEmail(id, email)
                .orElseThrow(NotificationNotFoundException::new);
        notification.markRead(Instant.now().truncatedTo(ChronoUnit.MICROS));
        return NotificationResponse.from(notification);
    }
}
