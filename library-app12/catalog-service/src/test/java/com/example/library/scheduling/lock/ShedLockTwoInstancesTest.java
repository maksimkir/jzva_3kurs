package com.example.library.scheduling.lock;

import com.example.library.config.TimeConfig;
import com.example.library.idempotency.IdempotencyProperties;
import com.example.library.idempotency.IdempotencyRecord;
import com.example.library.idempotency.IdempotencyRecordRepository;
import com.example.library.idempotency.IdempotencyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР10 — ДВА інстанси сервісу (два окремі Spring-контексти) зі СПІЛЬНОЮ БД.
 * Обидва одночасно запускають @Scheduled-метод — ShedLock пропускає лише одного.
 * Розклад вимкнено (cron "-"), метод викликається тестом напряму через проксі ShedLock.
 */
class ShedLockTwoInstancesTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = QuartzAutoConfiguration.class)
    @EntityScan(basePackageClasses = {ScheduledJobRun.class, IdempotencyRecord.class})
    @EnableJpaRepositories(basePackageClasses = {ScheduledJobRunRepository.class, IdempotencyRecordRepository.class})
    @EnableConfigurationProperties(IdempotencyProperties.class)
    @Import({SchedulerLockConfig.class, IdempotencyKeyCleanupJob.class, IdempotencyService.class, TimeConfig.class})
    static class App {
    }

    private static final String DB = "jdbc:h2:mem:lab10shedlock;DB_CLOSE_DELAY=-1";

    private ConfigurableApplicationContext instanceA;
    private ConfigurableApplicationContext instanceB;

    private static ConfigurableApplicationContext start(String instanceId) {
        return new SpringApplicationBuilder(App.class)
                .web(WebApplicationType.NONE)
                .run(   // аргументи командного рядка мають пріоритет над application.yml
                        "--spring.datasource.url=" + DB,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--spring.datasource.driver-class-name=org.h2.Driver",
                        "--library.instance-id=" + instanceId,
                        "--library.idempotency.cleanup.cron=-");   // розклад вимкнено — запускаємо вручну
    }

    @BeforeEach
    void startTwoInstances() {
        instanceA = start("instance-A");
        instanceB = start("instance-B");
        JdbcTemplate jdbc = instanceA.getBean(JdbcTemplate.class);
        jdbc.update("delete from scheduled_job_runs");
        jdbc.update("delete from shedlock");
    }

    @AfterEach
    void stop() {
        instanceA.close();
        instanceB.close();
    }

    private long runs() {
        return instanceA.getBean(ScheduledJobRunRepository.class).countByJobName(IdempotencyKeyCleanupJob.LOCK_NAME);
    }

    @Test
    void bothInstancesTriggerAtTheSameTime_jobRunsOnlyOnce() {
        IdempotencyKeyCleanupJob jobA = instanceA.getBean(IdempotencyKeyCleanupJob.class);
        IdempotencyKeyCleanupJob jobB = instanceB.getBean(IdempotencyKeyCleanupJob.class);
        CountDownLatch go = new CountDownLatch(1);

        CompletableFuture<Void> a = CompletableFuture.runAsync(() -> { await(go); jobA.purgeExpiredKeys(); });
        CompletableFuture<Void> b = CompletableFuture.runAsync(() -> { await(go); jobB.purgeExpiredKeys(); });
        go.countDown();
        CompletableFuture.allOf(a, b).join();

        assertThat(runs()).isEqualTo(1);
        String lockedBy = instanceA.getBean(JdbcTemplate.class)
                .queryForObject("select count(*) from shedlock where name = ?", String.class, IdempotencyKeyCleanupJob.LOCK_NAME);
        assertThat(lockedBy).isEqualTo("1");
    }

    @Test
    void secondInstanceRightAfterFirst_isSkippedWhileLockIsHeld() {
        instanceA.getBean(IdempotencyKeyCleanupJob.class).purgeExpiredKeys();
        instanceB.getBean(IdempotencyKeyCleanupJob.class).purgeExpiredKeys(); // lockAtLeastFor = 30s ще не минув

        assertThat(runs()).isEqualTo(1);
        assertThat(instanceA.getBean(ScheduledJobRunRepository.class).findTop20ByOrderByIdDesc().get(0).getInstanceId())
                .isEqualTo("instance-A");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
