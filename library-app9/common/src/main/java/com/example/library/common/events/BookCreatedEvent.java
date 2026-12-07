package com.example.library.common.events;

import java.time.Instant;
import java.util.UUID;

/** ЛР8, бізнес-дія №1: у каталозі створено нову книгу. */
public record BookCreatedEvent(UUID eventId, Long bookId, String title, String author, Instant occurredAt)
        implements BookEvent {

    public static BookCreatedEvent of(Long bookId, String title, String author) {
        return new BookCreatedEvent(UUID.randomUUID(), bookId, title, author, Instant.now());
    }
}
