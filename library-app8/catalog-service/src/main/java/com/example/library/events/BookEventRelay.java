package com.example.library.events;

import com.example.library.common.events.BookEvent;
import com.example.library.common.events.BookEventsTopology;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * ЛР8 — передає подію в RabbitMQ ЛИШЕ ПІСЛЯ КОМІТУ транзакції BookService.
 * <p>
 * BookService всередині транзакції робить {@code publishEvent(event)} — це лише локальна подія Spring.
 * {@code @TransactionalEventListener(AFTER_COMMIT)} викликає цей метод, коли транзакція успішно зафіксована.
 * Транзакція відкотилась (помилка, rollback) — метод не викликається взагалі, у брокер нічого не йде.
 * <p>
 * Прямого HTTP-виклику notification-service немає: catalog-service знає лише exchange і routing key.
 * Брокер недоступний — книга вже збережена, тому відповідь клієнту успішна, а збій пишемо в лог (ERROR).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookEventRelay {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishAfterCommit(BookEvent event) {
        String routingKey = BookEventsTopology.routingKey(event);
        try {
            rabbitTemplate.convertAndSend(BookEventsTopology.EXCHANGE, routingKey, event);
            log.info("[events] published {} eventId={} bookId={}", routingKey, event.eventId(), event.bookId());
        } catch (AmqpException e) {
            log.error("[events] broker unavailable, {} eventId={} bookId={} NOT published: {}",
                    routingKey, event.eventId(), event.bookId(), e.toString());
        }
    }
}
