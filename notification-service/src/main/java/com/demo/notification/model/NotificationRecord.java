package com.demo.notification.model;

public record NotificationRecord(
        String recipientEmail,
        String subject,
        String body
) {
}
