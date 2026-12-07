package com.example.library.common.events;

import java.time.Instant;
import java.util.UUID;

/** ЛР8, бізнес-дія №3: книгу видалено з каталогу. */
public record BookDeletedEvent(UUID eventId, Long bookId, Instant occurredAt) implements BookEvent {

    public static BookDeletedEvent of(Long bookId) {
        return new BookDeletedEvent(UUID.randomUUID(), bookId, Instant.now());
    }
}
