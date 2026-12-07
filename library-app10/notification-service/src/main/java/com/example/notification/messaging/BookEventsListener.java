package com.example.notification.messaging;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookDeletedEvent;
import com.example.library.common.events.BookEventsTopology;
import com.example.library.common.events.BookUpdatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * ЛР8 — слухач черги notification.book-events. Тип події визначається з повідомлення (заголовок __TypeId__),
 * і Spring викликає відповідний @RabbitHandler. Логіки тут немає — лише передача в {@link BookEventHandler}.
 * <p>
 * Підтвердження (ack) — автоматичне, ПІСЛЯ успішного виходу з методу. Сервіс впав посеред обробки —
 * повідомлення не підтверджене, RabbitMQ доставить його знову.
 */
@Component
@RequiredArgsConstructor
@RabbitListener(id = BookEventsListener.ID, queues = BookEventsTopology.QUEUE)
public class BookEventsListener {

    public static final String ID = "bookEvents";

    private final BookEventHandler handler;

    @RabbitHandler
    public void onCreated(BookCreatedEvent event) {
        handler.handle(event);
    }

    @RabbitHandler
    public void onUpdated(BookUpdatedEvent event) {
        handler.handle(event);
    }

    @RabbitHandler
    public void onDeleted(BookDeletedEvent event) {
        handler.handle(event);
    }
}
