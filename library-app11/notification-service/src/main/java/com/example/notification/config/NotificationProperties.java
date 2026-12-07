package com.example.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param subscribers кому надсилаються листи
 */
@ConfigurationProperties(prefix = "notification")
public record NotificationProperties(String subscribers) {
}
