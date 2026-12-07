package com.example.notification;

import com.example.library.common.events.BookCreatedEvent;
import com.example.library.common.events.BookDeletedEvent;
import com.example.library.common.events.BookUpdatedEvent;
import com.example.notification.messaging.BookEventHandler;
import com.example.notification.digest.NewBooksDigestService;
import com.example.notification.mail.MailGateway;
import com.example.notification.scheduling.QuartzJobsConfig;
import com.example.notification.store.PendingAnnouncementRepository;
import com.example.notification.store.ProcessedEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.quartz.LocalDataSourceJobStore;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * IT: увесь notification-service як окремий Spring Boot застосунок (випадковий порт) на H2:
 * справжні Liquibase, JPA, Quartz JDBC store, обробник подій і ендпоінти результату.
 * Брокер тут не потрібен (слухач RabbitMQ не стартує) — обробник подій викликається напряму;
 * зі справжнім RabbitMQ — BrokerConsumerTest.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:notification;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.quartz.properties.org.quartz.jobStore.driverDelegateClass=org.quartz.impl.jdbcjobstore.StdJDBCDelegate",
        "spring.quartz.properties.org.quartz.jobStore.isClustered=false",
        "spring.quartz.auto-startup=false",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
class NotificationServiceIntegrationTest {

    @TestConfiguration
    static class Mail {
        @Bean
        @Primary
        RecordingMail recordingMail() {
            return new RecordingMail();
        }
    }

    static class RecordingMail implements MailGateway {
        final List<String> subjects = new CopyOnWriteArrayList<>();
        volatile boolean fail;

        @Override
        public void send(String to, String subject, String body) {
            if (fail) {
                throw new IllegalStateException("SMTP down (test)");
            }
            subjects.add(subject);
        }
    }

    @Autowired private TestRestTemplate rest;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private Scheduler scheduler;
    @Autowired private NewBooksDigestService digest;
    @Autowired private BookEventHandler handler;
    @Autowired private PendingAnnouncementRepository repository;
    @Autowired private ProcessedEventRepository processedEvents;
    @Autowired private RecordingMail mail;

    @BeforeEach
    void clean() {
        repository.deleteAll();
        processedEvents.deleteAll();
        mail.subjects.clear();
        mail.fail = false;
    }

    private Map<String, Object> announcement(long bookId) {
        ResponseEntity<Map> response = rest.getForEntity("/api/announcements/" + bookId, Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    @Test
    void liquibase_createsOwnTablesAndQuartzTables_andJobIsPersisted() throws Exception {
        List<String> tables = jdbc.queryForList("select upper(table_name) from information_schema.tables "
                + "where upper(table_name) like 'QRTZ\\_%' escape '\\' or upper(table_name) in ('PENDING_ANNOUNCEMENTS', 'PROCESSED_EVENTS')", String.class);
        assertThat(tables).hasSize(13).contains("PENDING_ANNOUNCEMENTS", "PROCESSED_EVENTS", "QRTZ_JOB_DETAILS", "QRTZ_TRIGGERS");

        assertThat(scheduler.getMetaData().getJobStoreClass()).isEqualTo(LocalDataSourceJobStore.class);
        assertThat(scheduler.checkExists(QuartzJobsConfig.DIGEST_JOB)).isTrue();
        assertThat(jdbc.queryForList("select trigger_name from qrtz_triggers", String.class)).containsExactly("newBooksDigestHourly");
    }

    @Test
    void createdEvent_resultVisibleThroughEndpoint() {
        handler.handle(BookCreatedEvent.of(42L, "Domain-Driven Design", "Eric Evans"));

        assertThat(announcement(42L)).containsEntry("title", "Domain-Driven Design").containsEntry("status", "PENDING");
        assertThat(rest.getForObject("/api/events", List.class)).hasSize(1);
        assertThat(mail.subjects).containsExactly("Нова книга в бібліотеці: Domain-Driven Design");
    }

    @Test
    void sameEventTwice_realDatabase_storedOnceAndEmailedOnce() {
        BookCreatedEvent event = BookCreatedEvent.of(42L, "Domain-Driven Design", "Eric Evans");

        assertThat(handler.handle(event)).isEqualTo(BookEventHandler.Outcome.APPLIED);
        assertThat(handler.handle(event)).isEqualTo(BookEventHandler.Outcome.DUPLICATE);

        assertThat(repository.count()).isEqualTo(1);
        assertThat(processedEvents.count()).isEqualTo(1);
        assertThat(mail.subjects).hasSize(1);
    }

    @Test
    void updatedThenDeleted_statusChangesAndCancelledBookIsNotInDigest() {
        handler.handle(BookCreatedEvent.of(1L, "Release It", "Nygard"));
        handler.handle(BookCreatedEvent.of(2L, "Accelerate", "Nicole Forsgren"));

        handler.handle(BookUpdatedEvent.of(1L, "Release It! 2nd ed.", "Michael Nygard"));
        handler.handle(BookDeletedEvent.of(2L));

        assertThat(announcement(1L)).containsEntry("title", "Release It! 2nd ed.").containsEntry("status", "PENDING");
        assertThat(announcement(2L)).containsEntry("status", "CANCELLED");
        mail.subjects.clear();
        assertThat(digest.sendDigest(50, "readers@library.local")).isEqualTo(1);
        assertThat(announcement(1L)).containsEntry("status", "ANNOUNCED");
        assertThat(rest.getForEntity("/api/announcements/999", Map.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void digest_runTwice_secondRunChangesNothing() {
        handler.handle(BookCreatedEvent.of(1L, "Release It!", "Michael Nygard"));
        handler.handle(BookCreatedEvent.of(2L, "Accelerate", "Nicole Forsgren"));
        mail.subjects.clear();

        assertThat(digest.sendDigest(50, "readers@library.local")).isEqualTo(2);
        assertThat(digest.sendDigest(50, "readers@library.local")).isZero();
        assertThat(mail.subjects).containsExactly("Новинки бібліотеки (2)");
    }

    @Test
    void digest_mailFails_nothingMarked_nextAttemptSendsSameBooks() {
        handler.handle(BookCreatedEvent.of(3L, "Refactoring", "Martin Fowler"));
        mail.subjects.clear();
        mail.fail = true;

        assertThatThrownBy(() -> digest.sendDigest(50, "readers@library.local")).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("select count(*) from pending_announcements where announced_at is null", Integer.class)).isEqualTo(1);

        mail.fail = false;
        assertThat(digest.sendDigest(50, "readers@library.local")).isEqualTo(1);
    }
}
