package com.example.library.common;

import com.example.library.common.bookinfo.AvailabilityInfo;
import com.example.library.common.bookinfo.RatingInfo;
import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookDeletedEvent;
import com.example.library.common.events.BookEventsTopology;
import com.example.library.common.events.BookUpdatedEvent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Контракти між сервісами: фабричні методи і семантика значень (record equals). */
class CommonDtoTest {

    @Test
    void ratingInfo_of_isAvailableWithValues() {
        RatingInfo rating = RatingInfo.of(4.5, 120);

        assertThat(rating.available()).isTrue();
        assertThat(rating.average()).isEqualTo(4.5);
        assertThat(rating.votes()).isEqualTo(120);
        assertThat(rating.error()).isNull();
    }

    @Test
    void ratingInfo_unavailable_carriesReasonWithoutValues() {
        RatingInfo rating = RatingInfo.unavailable("тайм-аут");

        assertThat(rating.available()).isFalse();
        assertThat(rating.average()).isNull();
        assertThat(rating.error()).isEqualTo("тайм-аут");
    }

    @Test
    void availabilityInfo_factories_setFlagsAndValues() {
        assertThat(AvailabilityInfo.of(3, 7)).isEqualTo(new AvailabilityInfo(true, 3, 7, null));
        assertThat(AvailabilityInfo.unavailable("catalog down").available()).isFalse();
        assertThat(AvailabilityInfo.unavailable("catalog down").error()).isEqualTo("catalog down");
    }

    @Test
    void bookEvents_factories_generateUniqueEventIdAndCarryData() {
        BookCreatedEvent first = BookCreatedEvent.of(1L, "Clean Code", "Robert C. Martin");
        BookCreatedEvent second = BookCreatedEvent.of(1L, "Clean Code", "Robert C. Martin");

        assertThat(first.eventId()).isNotNull().isNotEqualTo(second.eventId());
        assertThat(first.bookId()).isEqualTo(1L);
        assertThat(first.occurredAt()).isNotNull();
        assertThat(BookUpdatedEvent.of(2L, "T", "A").title()).isEqualTo("T");
        assertThat(BookDeletedEvent.of(3L).bookId()).isEqualTo(3L);
    }

    @Test
    void topology_routingKeyDependsOnEventType_andMatchesBinding() {
        assertThat(BookEventsTopology.routingKey(BookCreatedEvent.of(1L, "T", "A"))).isEqualTo("book.created");
        assertThat(BookEventsTopology.routingKey(BookUpdatedEvent.of(1L, "T", "A"))).isEqualTo("book.updated");
        assertThat(BookEventsTopology.routingKey(BookDeletedEvent.of(1L))).isEqualTo("book.deleted");
        assertThat(BookEventsTopology.DEAD_LETTER_QUEUE).isEqualTo("notification.book-events.dlq");
    }
}
