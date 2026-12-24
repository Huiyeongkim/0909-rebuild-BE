package com.gonggugonggu.notification.controller;

import com.gonggugonggu.notification.dto.NotificationPageResponse;
import com.gonggugonggu.notification.dto.NotificationResponse;
import com.gonggugonggu.notification.service.NotificationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/operator/notifications")
public class OperatorNotificationController {
    private final NotificationService service;

    public OperatorNotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public NotificationPageResponse list(Authentication authentication,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return service.listMine(authentication.getName(), page, size);
    }

    @PatchMapping("/{notificationId}")
    public NotificationResponse markRead(Authentication authentication, @PathVariable Long notificationId) {
        return service.markRead(authentication.getName(), notificationId);
    }
}
