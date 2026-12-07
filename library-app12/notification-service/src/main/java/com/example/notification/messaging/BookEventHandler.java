package com.example.notification.messaging;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookDeletedEvent;
import com.example.library.common.events.BookEvent;
import com.example.library.common.events.BookEventsTopology;
import com.example.library.common.events.BookUpdatedEvent;
import com.example.notification.config.NotificationProperties;
import com.example.notification.mail.MailGateway;
import com.example.notification.store.PendingAnnouncement;
import com.example.notification.store.PendingAnnouncementRepository;
import com.example.notification.store.ProcessedEvent;
import com.example.notification.store.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * ЛР8 — що notification-service робить з подіями catalog-service (результат видно в GET /api/announcements):
 * <ol>
 *   <li><b>книгу створено</b> → книга стає в чергу дайджесту (PENDING) + лист «Нова книга» підписникам;</li>
 *   <li><b>книгу змінено</b> → оновлюються назва й автор у черзі дайджесту (якщо дайджест ще не надіслано);</li>
 *   <li><b>книгу видалено</b> → книга скасовується (CANCELLED) і в дайджест не потрапить.</li>
 * </ol>
 * <b>Ідемпотентність:</b> eventId кожної обробленої події записується в processed_events у тій самій транзакції.
 * Та сама подія вдруге → DUPLICATE, нічого не змінюється і лист не надсилається повторно.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookEventHandler {

    public enum Outcome { APPLIED, DUPLICATE }

    private final PendingAnnouncementRepository announcements;
    private final ProcessedEventRepository processedEvents;
    private final MailGateway mailGateway;
    private final NotificationProperties properties;
    private final Clock clock;

    @Transactional
    public Outcome handle(BookEvent event) {
        if (processedEvents.existsById(event.eventId())) {
            log.info("[events] {} already processed — duplicate delivery ignored", event.eventId());
            return Outcome.DUPLICATE;
        }
        if (event instanceof BookCreatedEvent created) {
            onCreated(created);
        } else if (event instanceof BookUpdatedEvent updated) {
            onUpdated(updated);
        } else if (event instanceof BookDeletedEvent deleted) {
            onDeleted(deleted);
        }
        processedEvents.save(new ProcessedEvent(event.eventId(), BookEventsTopology.routingKey(event), event.bookId(), now()));
        return Outcome.APPLIED;
    }

    private void onCreated(BookCreatedEvent event) {
        if (announcements.existsByBookId(event.bookId())) {
            log.info("[events] book {} is already queued — nothing to add", event.bookId());
            return;
        }
        PendingAnnouncement pending = new PendingAnnouncement();
        pending.setBookId(event.bookId());
        pending.setTitle(event.title());
        pending.setAuthor(event.author());
        pending.setReceivedAt(now());
        announcements.save(pending);
        log.info("[events] book {} queued for the digest", event.bookId());
        try {
            mailGateway.send(properties.subscribers(),
                    "Нова книга в бібліотеці: " + event.title(),
                    "«" + event.title() + "» — " + event.author() + ". Чекаємо на вас!");
        } catch (RuntimeException e) { // лист — best effort: книга вже в черзі і потрапить у дайджест
            log.error("[events] 'new book' email for book {} failed, it will still be in the digest: {}",
                    event.bookId(), e.toString());
        }
    }

    private void onUpdated(BookUpdatedEvent event) {
        announcements.findByBookId(event.bookId())
                .filter(PendingAnnouncement::isPending)
                .ifPresentOrElse(pending -> {
                    pending.setTitle(event.title());   // dirty checking -> UPDATE при коміті
                    pending.setAuthor(event.author());
                    log.info("[events] book {} updated in the digest queue", event.bookId());
                }, () -> log.info("[events] book {} is not pending — update not needed", event.bookId()));
    }

    private void onDeleted(BookDeletedEvent event) {
        announcements.findByBookId(event.bookId())
                .filter(PendingAnnouncement::isPending)
                .ifPresentOrElse(pending -> {
                    pending.setCancelledAt(now());
                    log.info("[events] book {} removed from the digest queue", event.bookId());
                }, () -> log.info("[events] book {} is not pending — nothing to cancel", event.bookId()));
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
