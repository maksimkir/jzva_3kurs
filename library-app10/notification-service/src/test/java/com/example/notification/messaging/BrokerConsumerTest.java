package com.example.notification.messaging;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookEventsTopology;
import com.example.notification.mail.MailGateway;
import com.example.notification.store.PendingAnnouncement;
import com.example.notification.store.PendingAnnouncementRepository;
import com.example.notification.store.ProcessedEventRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.MessageListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * ЛР8 — споживач зі СПРАВЖНІМ RabbitMQ (Testcontainers) і H2. Якщо Docker не запущено, тест пропускається.
 * Події надсилаються так само, як це робить catalog-service: у exchange library.book-events, тіло — DTO з common.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notification-broker;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.quartz.properties.org.quartz.jobStore.driverDelegateClass=org.quartz.impl.jdbcjobstore.StdJDBCDelegate",
        "spring.quartz.properties.org.quartz.jobStore.isClustered=false",
        "spring.quartz.auto-startup=false",
        "spring.rabbitmq.listener.simple.retry.initial-interval=100ms"
})
class BrokerConsumerTest {

    @Container
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:3.13-management");

    @MockBean private MailGateway mail;
    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private RabbitAdmin rabbitAdmin;
    @Autowired private RabbitListenerEndpointRegistry listeners;
    @Autowired private PendingAnnouncementRepository announcements;
    @Autowired private ProcessedEventRepository processedEvents;

    private MessageListenerContainer consumer() {
        return listeners.getListenerContainer(BookEventsListener.ID);
    }

    @BeforeEach
    void clean() {
        consumer().start();
        rabbitAdmin.purgeQueue(BookEventsTopology.DEAD_LETTER_QUEUE, false);
        announcements.deleteAll();
        processedEvents.deleteAll();
    }

    @AfterEach
    void startConsumer() {
        consumer().start();
    }

    private void publish(Object event, String routingKey) {
        rabbitTemplate.convertAndSend(BookEventsTopology.EXCHANGE, routingKey, event);
    }

    // ---------- Сценарій 1 (бік споживача): подія -> видимий результат ----------
    @Test
    void publishedEvent_isConsumed_andResultIsStored() {
        publish(BookCreatedEvent.of(1L, "Release It!", "Michael Nygard"), BookEventsTopology.CREATED);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(announcements.findByBookId(1L)).get()
                        .extracting(PendingAnnouncement::getStatus).isEqualTo(PendingAnnouncement.Status.PENDING));
    }

    // ---------- Сценарій 4: споживач зупинений -> після старту обробляє обидві події ----------
    @Test
    void consumerStopped_twoEventsWait_thenBothProcessedAfterRestart() {
        // Arrange: «notification-service не працює»
        consumer().stop();

        // Act: дві бізнес-дії
        publish(BookCreatedEvent.of(10L, "Refactoring", "Martin Fowler"), BookEventsTopology.CREATED);
        publish(BookCreatedEvent.of(11L, "Accelerate", "Nicole Forsgren"), BookEventsTopology.CREATED);

        // Assert 1: нічого не оброблено, обидві події чекають у черзі
        await().atMost(Duration.ofSeconds(5)).until(() ->
                rabbitAdmin.getQueueInfo(BookEventsTopology.QUEUE).getMessageCount() == 2);
        assertThat(announcements.count()).isZero();

        // Act 2: «повторний запуск»
        consumer().start();

        // Assert 2: обидві оброблені, черга порожня
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(announcements.count()).isEqualTo(2));
        assertThat(rabbitAdmin.getQueueInfo(BookEventsTopology.QUEUE).getMessageCount()).isZero();
    }

    // ---------- Сценарій 5 (через брокер): та сама подія двічі ----------
    @Test
    void sameEventDeliveredTwice_processedOnce() {
        BookCreatedEvent event = BookCreatedEvent.of(20L, "Domain-Driven Design", "Eric Evans");

        publish(event, BookEventsTopology.CREATED);
        publish(event, BookEventsTopology.CREATED);

        await().atMost(Duration.ofSeconds(10)).until(() ->
                rabbitAdmin.getQueueInfo(BookEventsTopology.QUEUE).getMessageCount() == 0 && processedEvents.count() == 1);
        assertThat(announcements.count()).isEqualTo(1);
    }

    // ---------- Зіпсоване повідомлення: 3 спроби, потім DLQ (не губиться і не блокує чергу) ----------
    @Test
    void unreadableMessage_goesToDeadLetterQueue_andNextEventsAreStillProcessed() {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setHeader("__TypeId__", "com.example.library.common.events.BookCreatedEvent");
        rabbitTemplate.send(BookEventsTopology.EXCHANGE, BookEventsTopology.CREATED,
                new Message("{not json".getBytes(StandardCharsets.UTF_8), props));
        publish(BookCreatedEvent.of(30L, "Working Effectively with Legacy Code", "Michael Feathers"), BookEventsTopology.CREATED);

        await().atMost(Duration.ofSeconds(15)).until(() ->
                rabbitAdmin.getQueueInfo(BookEventsTopology.DEAD_LETTER_QUEUE).getMessageCount() == 1);
        await().atMost(Duration.ofSeconds(10)).until(() -> announcements.findByBookId(30L).isPresent());
    }
}
