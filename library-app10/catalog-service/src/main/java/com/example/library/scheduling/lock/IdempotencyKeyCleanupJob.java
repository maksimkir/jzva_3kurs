package com.example.library.scheduling.lock;

import com.example.library.idempotency.IdempotencyService;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

/**
 * ЛР10 — @Scheduled-метод, захищений ShedLock: видаляє прострочені Idempotency-Key (старші за library.idempotency.ttl).
 * <ul>
 *   <li>{@code @Scheduled(cron)} — спрацьовує на КОЖНОМУ інстансі;</li>
 *   <li>{@code @SchedulerLock} — але виконується лише на тому, хто отримав блокування в таблиці shedlock;</li>
 *   <li>{@code lockAtLeastFor} — блокування тримається щонайменше стільки, навіть якщо робота швидка:
 *       інстанс з трохи іншим годинником не виконає той самий запуск повторно;</li>
 *   <li>{@code lockAtMostFor} — якщо інстанс упав посеред роботи, блокування зніметься саме.</li>
 * </ul>
 * Кожен фактичний запуск записується в scheduled_job_runs з ідентифікатором інстансу.
 */
@Slf4j
@Component
public class IdempotencyKeyCleanupJob {

    public static final String LOCK_NAME = "idempotencyKeyCleanup";

    private final IdempotencyService idempotency;
    private final ScheduledJobRunRepository runs;
    private final Clock clock;
    private final String instanceId;

    public IdempotencyKeyCleanupJob(IdempotencyService idempotency, ScheduledJobRunRepository runs, Clock clock,
                                    @Value("${library.instance-id}") String instanceId) {
        this.idempotency = idempotency;
        this.runs = runs;
        this.clock = clock;
        this.instanceId = instanceId;
    }

    @Scheduled(cron = "${library.idempotency.cleanup.cron}", zone = "UTC")
    @SchedulerLock(name = LOCK_NAME,
            lockAtLeastFor = "${library.idempotency.cleanup.lock-at-least-for}",
            lockAtMostFor = "${library.idempotency.cleanup.lock-at-most-for}")
    public void purgeExpiredKeys() {
        int deleted = idempotency.deleteExpired();
        runs.save(new ScheduledJobRun(LOCK_NAME, instanceId, clock.instant().truncatedTo(ChronoUnit.MICROS), deleted));
        log.info("[shedlock] {} executed on instance '{}': {} expired idempotency key(s) deleted", LOCK_NAME, instanceId, deleted);
    }
}
