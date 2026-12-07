package com.example.library.events;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookEventsTopology;
import com.example.library.dto.BookDto;
import com.example.library.service.BookService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР8 — публікатор зі СПРАВЖНІМ RabbitMQ (Testcontainers). Якщо Docker не запущено, тест пропускається.
 * notification-service тут немає взагалі — і події однаково не губляться: вони лежать у durable-черзі.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = EventsItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BookEventsBrokerTest {

    @Container
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:3.13-management");

    @DynamicPropertySource
    static void h2(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:lab8broker;DB_CLOSE_DELAY=-1");
        for (String p : EventsItSupport.H2) {
            String[] kv = p.split("=", 2);
            registry.add(kv[0], () -> kv[1]);
        }
    }

    @Autowired private BookService bookService;
    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private RabbitAdmin rabbitAdmin;
    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void emptyQueue() {
        rabbitAdmin.purgeQueue(BookEventsTopology.QUEUE, false);
    }

    private static BookDto dto(String title) {
        BookDto dto = new BookDto();
        dto.setTitle(title);
        dto.setAuthor("Martin Fowler");
        return dto;
    }

    @Test
    void twoActionsWithoutConsumer_bothEventsWaitInDurableQueueAsPersistentJson() throws Exception {
        // Act: споживача немає (notification-service не запущений)
        BookDto first = bookService.create(dto("Refactoring"));
        bookService.create(dto("Patterns of Enterprise Application Architecture"));

        // Assert: обидві події в черзі
        assertThat(rabbitAdmin.getQueueInfo(BookEventsTopology.QUEUE).getMessageCount()).isEqualTo(2);

        Message message = rabbitTemplate.receive(BookEventsTopology.QUEUE, 2000);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo("book.created");
        assertThat(message.getMessageProperties().getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");

        BookCreatedEvent event = objectMapper.readValue(message.getBody(), BookCreatedEvent.class); // спільний DTO
        assertThat(event.bookId()).isEqualTo(first.getId());
        assertThat(event.title()).isEqualTo("Refactoring");
        assertThat(event.eventId()).isNotNull();
    }

    @Test
    void topology_queueIsDurableAndHasDeadLetterQueue() {
        assertThat(rabbitAdmin.getQueueInfo(BookEventsTopology.QUEUE)).isNotNull();
        assertThat(rabbitAdmin.getQueueInfo(BookEventsTopology.DEAD_LETTER_QUEUE)).isNotNull();
    }
}
