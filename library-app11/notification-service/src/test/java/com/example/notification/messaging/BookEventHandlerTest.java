package com.example.notification.messaging;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookDeletedEvent;
import com.example.library.common.events.BookUpdatedEvent;
import com.example.notification.config.NotificationProperties;
import com.example.notification.mail.MailGateway;
import com.example.notification.store.PendingAnnouncement;
import com.example.notification.store.PendingAnnouncementRepository;
import com.example.notification.store.ProcessedEvent;
import com.example.notification.store.ProcessedEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ЛР8 — unit-тести споживача (без Spring і без брокера): репозиторії й пошта — Mockito-моки.
 * Головне — сценарій 5: та сама подія вдруге не змінює результат.
 */
@ExtendWith(MockitoExtension.class)
class BookEventHandlerTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Mock private PendingAnnouncementRepository announcements;
    @Mock private ProcessedEventRepository processedEvents;
    @Mock private MailGateway mail;

    /** «База» оброблених eventId: existsById бачить те, що зберіг save (як справжня таблиця). */
    private final Set<UUID> processedIds = new HashSet<>();

    private BookEventHandler handler() {
        lenient().when(processedEvents.existsById(any(UUID.class))).thenAnswer(inv -> processedIds.contains(inv.<UUID>getArgument(0)));
        lenient().when(processedEvents.save(any(ProcessedEvent.class))).thenAnswer(inv -> {
            ProcessedEvent e = inv.getArgument(0);
            processedIds.add(e.getEventId());
            return e;
        });
        return new BookEventHandler(announcements, processedEvents, mail,
                new NotificationProperties("readers@library.local"), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static PendingAnnouncement pending(Long bookId, String title) {
        PendingAnnouncement p = new PendingAnnouncement();
        p.setBookId(bookId);
        p.setTitle(title);
        p.setAuthor("Author");
        p.setReceivedAt(NOW);
        return p;
    }

    // ---------- Сценарій 5: повторна доставка тієї самої події ----------
    @Test
    void sameCreatedEventTwice_secondIsDuplicate_bookQueuedOnceAndEmailedOnce() {
        // Arrange
        BookEventHandler handler = handler();
        BookCreatedEvent event = BookCreatedEvent.of(7L, "Release It!", "Michael Nygard");
        when(announcements.existsByBookId(7L)).thenReturn(false);

        // Act
        BookEventHandler.Outcome first = handler.handle(event);
        BookEventHandler.Outcome second = handler.handle(event);

        // Assert: результат після другої доставки такий самий, як після першої
        assertThat(first).isEqualTo(BookEventHandler.Outcome.APPLIED);
        assertThat(second).isEqualTo(BookEventHandler.Outcome.DUPLICATE);
        verify(announcements, times(1)).save(any(PendingAnnouncement.class));
        verify(mail, times(1)).send(anyString(), anyString(), anyString());
        verify(processedEvents, times(1)).save(any(ProcessedEvent.class));
    }

    @Test
    void sameDeletedEventTwice_stateUnchangedAfterSecond() {
        // Arrange
        BookEventHandler handler = handler();
        PendingAnnouncement book = pending(3L, "Refactoring");
        when(announcements.findByBookId(3L)).thenReturn(Optional.of(book));
        BookDeletedEvent event = BookDeletedEvent.of(3L);

        // Act
        handler.handle(event);
        Instant cancelledAfterFirst = book.getCancelledAt();
        BookEventHandler.Outcome second = handler.handle(event);

        // Assert
        assertThat(second).isEqualTo(BookEventHandler.Outcome.DUPLICATE);
        assertThat(book.getStatus()).isEqualTo(PendingAnnouncement.Status.CANCELLED);
        assertThat(book.getCancelledAt()).isEqualTo(cancelledAfterFirst);
    }

    // ---------- Три бізнес-дії ----------
    @Test
    void created_newBook_queuedAsPendingAndEmailSent() {
        // Arrange
        when(announcements.existsByBookId(7L)).thenReturn(false);

        // Act
        handler().handle(BookCreatedEvent.of(7L, "Release It!", "Michael Nygard"));

        // Assert
        ArgumentCaptor<PendingAnnouncement> saved = ArgumentCaptor.forClass(PendingAnnouncement.class);
        verify(announcements).save(saved.capture());
        assertThat(saved.getValue().getBookId()).isEqualTo(7L);
        assertThat(saved.getValue().getStatus()).isEqualTo(PendingAnnouncement.Status.PENDING);
        assertThat(saved.getValue().getReceivedAt()).isEqualTo(NOW);
        verify(mail).send(eq("readers@library.local"), contains("Release It!"), anyString());
    }

    @Test
    void created_bookAlreadyQueuedByAnotherEvent_noSecondRowAndNoEmail() {
        // Arrange
        when(announcements.existsByBookId(7L)).thenReturn(true);

        // Act
        BookEventHandler.Outcome outcome = handler().handle(BookCreatedEvent.of(7L, "Release It!", "Michael Nygard"));

        // Assert
        assertThat(outcome).isEqualTo(BookEventHandler.Outcome.APPLIED);
        verify(announcements, never()).save(any());
        verify(mail, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void created_mailFails_bookStillQueued() {
        // Arrange
        when(announcements.existsByBookId(7L)).thenReturn(false);
        doThrow(new IllegalStateException("SMTP down")).when(mail).send(anyString(), anyString(), anyString());

        // Act
        BookEventHandler.Outcome outcome = handler().handle(BookCreatedEvent.of(7L, "Release It!", "Michael Nygard"));

        // Assert
        assertThat(outcome).isEqualTo(BookEventHandler.Outcome.APPLIED);
        verify(announcements).save(any(PendingAnnouncement.class));
    }

    @Test
    void updated_pendingBook_titleAndAuthorChanged() {
        // Arrange
        PendingAnnouncement book = pending(5L, "Old title");
        when(announcements.findByBookId(5L)).thenReturn(Optional.of(book));

        // Act
        handler().handle(BookUpdatedEvent.of(5L, "New title", "New author"));

        // Assert
        assertThat(book.getTitle()).isEqualTo("New title");
        assertThat(book.getAuthor()).isEqualTo("New author");
    }

    @Test
    void updatedOrDeleted_alreadyAnnouncedBook_isNotChanged() {
        // Arrange
        PendingAnnouncement book = pending(5L, "Old title");
        book.setAnnouncedAt(NOW);
        when(announcements.findByBookId(5L)).thenReturn(Optional.of(book));

        // Act
        handler().handle(BookUpdatedEvent.of(5L, "New title", "New author"));
        handler().handle(BookDeletedEvent.of(5L));

        // Assert
        assertThat(book.getTitle()).isEqualTo("Old title");
        assertThat(book.getStatus()).isEqualTo(PendingAnnouncement.Status.ANNOUNCED);
    }

    @Test
    void updatedOrDeleted_unknownBook_processedWithoutError() {
        // Arrange
        when(announcements.findByBookId(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThat(handler().handle(BookUpdatedEvent.of(99L, "T", "A"))).isEqualTo(BookEventHandler.Outcome.APPLIED);
        assertThat(handler().handle(BookDeletedEvent.of(99L))).isEqualTo(BookEventHandler.Outcome.APPLIED);
    }

    @Test
    void processedEvent_recordsTypeAndBook() {
        // Arrange
        when(announcements.findByBookId(3L)).thenReturn(Optional.empty());
        BookDeletedEvent event = BookDeletedEvent.of(3L);

        // Act
        handler().handle(event);

        // Assert
        ArgumentCaptor<ProcessedEvent> saved = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedEvents).save(saved.capture());
        assertThat(saved.getValue().getEventId()).isEqualTo(event.eventId());
        assertThat(saved.getValue().getEventType()).isEqualTo("book.deleted");
        assertThat(saved.getValue().getProcessedAt()).isEqualTo(NOW);
    }
}
