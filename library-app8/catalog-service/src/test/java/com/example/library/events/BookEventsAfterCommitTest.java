package com.example.library.events;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookDeletedEvent;
import com.example.library.common.events.BookEventsTopology;
import com.example.library.common.events.BookUpdatedEvent;
import com.example.library.dto.BookDto;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.ConnectException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * ЛР8, сценарії 1 і 2 з боку публікатора: справжні транзакції і BookEventRelay, брокер замінено моком RabbitTemplate.
 * Перевіряємо, КОЛИ подія йде в брокер: лише після коміту, і жодного разу — після rollback.
 */
@SpringBootTest(classes = EventsItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BookEventsAfterCommitTest {

    @DynamicPropertySource
    static void h2(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:lab8events;DB_CLOSE_DELAY=-1");
        for (String p : EventsItSupport.H2) {
            String[] kv = p.split("=", 2);
            registry.add(kv[0], () -> kv[1]);
        }
    }

    @MockBean private RabbitTemplate rabbitTemplate;
    @Autowired private BookService bookService;
    @Autowired private BookRepository books;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    @BeforeEach
    void clean() {
        books.deleteAll();
        clearInvocations(rabbitTemplate);
    }

    private static BookDto dto(String title) {
        BookDto dto = new BookDto();
        dto.setTitle(title);
        dto.setAuthor("Michael Nygard");
        dto.setPublishedYear(2018);
        return dto;
    }

    /** Скільки книг з такою назвою бачить ІНШЕ з'єднання (інший потік) — тобто лише зафіксовані дані. */
    private int committedRows(String title) {
        return CompletableFuture.supplyAsync(() ->
                jdbc.queryForObject("select count(*) from books where title = ?", Integer.class, title)).join();
    }

    // ---------- Сценарій 1: одна дія -> одна подія ----------
    @Test
    void create_publishesExactlyOneCreatedEvent_afterCommit() {
        // Arrange: у момент відправки дивимось, чи книга вже зафіксована в БД
        AtomicReference<Integer> rowsAtPublishTime = new AtomicReference<>();
        doAnswer(inv -> {
            rowsAtPublishTime.set(committedRows("Release It!"));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        // Act
        BookDto created = bookService.create(dto("Release It!"));

        // Assert
        verify(rabbitTemplate, times(1)).convertAndSend(eq(BookEventsTopology.EXCHANGE), eq("book.created"),
                isA(BookCreatedEvent.class));
        assertThat(rowsAtPublishTime.get()).as("подія публікується ПІСЛЯ коміту").isEqualTo(1);
        assertThat(created.getId()).isNotNull();
    }

    @Test
    void updateAndDelete_publishTheirOwnEvents() {
        // Arrange
        BookDto created = bookService.create(dto("Release It!"));
        clearInvocations(rabbitTemplate);

        // Act
        bookService.update(created.getId(), dto("Release It! 2nd ed."));
        bookService.delete(created.getId());

        // Assert
        verify(rabbitTemplate).convertAndSend(eq(BookEventsTopology.EXCHANGE), eq("book.updated"), isA(BookUpdatedEvent.class));
        verify(rabbitTemplate).convertAndSend(eq(BookEventsTopology.EXCHANGE), eq("book.deleted"), isA(BookDeletedEvent.class));
    }

    // ---------- Сценарій 2: дія з помилкою / rollback -> жодної події ----------
    @Test
    void create_thenTransactionRollsBack_noEventPublished() {
        // Act: книгу збережено і publishEvent уже викликано, але далі в тій самій транзакції — помилка
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            bookService.create(dto("Rolled back"));
            throw new IllegalStateException("next step of the business action failed");
        })).isInstanceOf(IllegalStateException.class);

        // Assert
        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
        assertThat(committedRows("Rolled back")).isZero();
    }

    @Test
    void updateOrDeleteUnknownBook_failsAndPublishesNothing() {
        assertThatThrownBy(() -> bookService.update(999L, dto("X"))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> bookService.delete(999L)).isInstanceOf(ResourceNotFoundException.class);

        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    // ---------- Брокер недоступний: книгу збережено, відповідь успішна, збій — у лозі ----------
    @Test
    void create_brokerDown_bookStillCreated() {
        // Arrange
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        // Act
        BookDto created = bookService.create(dto("Broker down"));

        // Assert
        assertThat(created.getId()).isNotNull();
        assertThat(committedRows("Broker down")).isEqualTo(1);
    }
}
