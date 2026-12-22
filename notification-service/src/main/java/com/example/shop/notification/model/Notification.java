package com.example.shop.notification.model;

import java.time.Instant;

public record Notification(String to, String subject, String body, Instant sentAt) {
}
