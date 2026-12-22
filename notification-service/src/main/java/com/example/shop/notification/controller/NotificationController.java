package com.example.shop.notification.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.notification.model.Notification;
import com.example.shop.notification.service.NotificationService;

@Tag(name = "Notifications")
@RestController
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "List the last 50 e-mails, newest first")
    @GetMapping("/notifications")
    public List<Notification> recent() {
        return notificationService.recent();
    }
}
