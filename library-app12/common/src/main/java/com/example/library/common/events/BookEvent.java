package com.example.library.common.events;

import java.time.Instant;
import java.util.UUID;

/**
 * ЛР8 — спільний контракт подій про книги (модуль common: лише DTO, без Spring).
 * catalog-service публікує їх у RabbitMQ, notification-service отримує. Інших спільних класів у сервісів немає.
 * <p>
 * {@code eventId} — унікальний id саме цієї події: за ним споживач розпізнає повторну доставку (ідемпотентність).
 */
public sealed interface BookEvent permits BookCreatedEvent, BookUpdatedEvent, BookDeletedEvent {

    UUID eventId();

    Long bookId();

    Instant occurredAt();
}
