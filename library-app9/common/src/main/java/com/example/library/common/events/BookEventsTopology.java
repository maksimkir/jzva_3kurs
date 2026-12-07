package com.example.library.common.events;

/**
 * ЛР8 — імена в RabbitMQ, про які домовились обидва сервіси (лише рядки, без Spring).
 * <pre>
 * catalog-service ──(routing key book.created / book.updated / book.deleted)──► exchange library.book-events (topic)
 *                                                                                  │ binding "book.*"
 *                                                                                  ▼
 *                                                       queue notification.book-events ──► notification-service
 *                                                                                  │ після 3 невдалих спроб
 *                                                                                  ▼
 *                                                       queue notification.book-events.dlq (розбір вручну)
 * </pre>
 * Черга durable, повідомлення persistent: поки notification-service не працює, події чекають у черзі.
 */
public final class BookEventsTopology {

    public static final String EXCHANGE = "library.book-events";

    public static final String QUEUE = "notification.book-events";
    public static final String BINDING_PATTERN = "book.*";

    public static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";

    public static final String CREATED = "book.created";
    public static final String UPDATED = "book.updated";
    public static final String DELETED = "book.deleted";

    private BookEventsTopology() {
    }

    /** Routing key для події: тип події видно в RabbitMQ без розбору тіла. */
    public static String routingKey(BookEvent event) {
        if (event instanceof BookCreatedEvent) {
            return CREATED;
        }
        if (event instanceof BookUpdatedEvent) {
            return UPDATED;
        }
        return DELETED;
    }
}
