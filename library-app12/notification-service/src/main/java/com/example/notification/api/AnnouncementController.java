package com.example.notification.api;

import com.example.notification.store.PendingAnnouncement;
import com.example.notification.store.PendingAnnouncementRepository;
import com.example.notification.store.ProcessedEvent;
import com.example.notification.store.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * ЛР8 — тут видно результат обробки подій (лише читання; змінюються дані тільки подіями з RabbitMQ).
 * <ul>
 *   <li>{@code GET /api/announcements} — черга дайджесту зі статусом PENDING / ANNOUNCED / CANCELLED;</li>
 *   <li>{@code GET /api/announcements/{bookId}} — одна книга;</li>
 *   <li>{@code GET /api/events} — останні оброблені події (eventId, тип, коли).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AnnouncementController {

    public record AnnouncementView(Long bookId, String title, String author, PendingAnnouncement.Status status,
                                   Instant receivedAt, Instant announcedAt, Instant cancelledAt) {
        static AnnouncementView of(PendingAnnouncement a) {
            return new AnnouncementView(a.getBookId(), a.getTitle(), a.getAuthor(), a.getStatus(),
                    a.getReceivedAt(), a.getAnnouncedAt(), a.getCancelledAt());
        }
    }

    public record ProcessedEventView(UUID eventId, String type, Long bookId, Instant processedAt) {
        static ProcessedEventView of(ProcessedEvent e) {
            return new ProcessedEventView(e.getEventId(), e.getEventType(), e.getBookId(), e.getProcessedAt());
        }
    }

    private final PendingAnnouncementRepository announcements;
    private final ProcessedEventRepository processedEvents;

    @GetMapping("/announcements")
    public List<AnnouncementView> announcements() {
        return announcements.findAllByOrderByIdAsc().stream().map(AnnouncementView::of).toList();
    }

    @GetMapping("/announcements/{bookId}")
    public ResponseEntity<AnnouncementView> announcement(@PathVariable Long bookId) {
        return ResponseEntity.of(announcements.findByBookId(bookId).map(AnnouncementView::of));
    }

    @GetMapping("/events")
    public List<ProcessedEventView> events() {
        return processedEvents.findTop50ByOrderByProcessedAtDesc().stream().map(ProcessedEventView::of).toList();
    }
}
