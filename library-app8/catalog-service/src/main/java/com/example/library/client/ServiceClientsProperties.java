package com.example.library.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ЛР7 — адреси інших сервісів (application.yml, префікс {@code library.services}).
 * Сервіси знають один про одного лише URL-адресу і DTO з модуля common — Maven-залежності між ними немає.
 * ЛР8: адреси notification-service тут немає — події йдуть через RabbitMQ (spring.rabbitmq.*).
 *
 * @param bookInfoUrl      базова адреса book-info-service
 * @param connectTimeoutMs тайм-аут з'єднання
 * @param readTimeoutMs    тайм-аут читання відповіді
 */
@ConfigurationProperties(prefix = "library.services")
public record ServiceClientsProperties(
        String bookInfoUrl,
        int connectTimeoutMs,
        int readTimeoutMs) {
}
