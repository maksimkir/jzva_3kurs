package com.example.notification.store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * ЛР8 — журнал уже оброблених подій. eventId — первинний ключ: та сама подія вдруге не обробляється
 * (RabbitMQ гарантує доставку «щонайменше один раз», тому повтор — нормальна ситуація).
 */
@Entity
@Table(name = "processed_events")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedEvent {

    @Id
    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "book_id", nullable = false)
    private Long bookId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;
}
