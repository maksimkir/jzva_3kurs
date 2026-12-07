package com.example.library.common.events;

import java.time.Instant;
import java.util.UUID;

/** ЛР8, бізнес-дія №2: у каталозі змінено назву / автора книги. */
public record BookUpdatedEvent(UUID eventId, Long bookId, String title, String author, Instant occurredAt)
        implements BookEvent {

    public static BookUpdatedEvent of(Long bookId, String title, String author) {
        return new BookUpdatedEvent(UUID.randomUUID(), bookId, title, author, Instant.now());
    }
}
