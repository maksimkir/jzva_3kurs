package com.example.library.idempotency;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * ЛР10 — зберігання відповідей за (користувач, Idempotency-Key). Кожен крок — окрема коротка транзакція,
 * незалежна від транзакції самої бізнес-дії.
 * <ol>
 *   <li>{@link #reserve} — новий ключ: запис IN_PROGRESS (UNIQUE(username, idem_key) не дасть двом запитам
 *       одночасно «зайняти» той самий ключ); існуючий — повертається для повтору;</li>
 *   <li>{@link #complete} — відповідь збережено (COMPLETED);</li>
 *   <li>{@link #release} — запит завершився 5xx або винятком: запис видаляється, клієнт може повторити.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    /** Результат спроби зайняти ключ. */
    public record Reservation(Kind kind, IdempotencyRecord record) {
        public enum Kind { NEW, REPLAY, IN_PROGRESS, MISMATCH }
    }

    private final IdempotencyRecordRepository repository;
    private final PlatformTransactionManager transactionManager;
    private final IdempotencyProperties properties;
    private final Clock clock;

    private TransactionTemplate newTransaction() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tx;
    }

    public Reservation reserve(String username, String key, String requestHash) {
        try {
            return newTransaction().execute(status -> repository.findByUsernameAndIdemKey(username, key)
                    .map(existing -> classify(existing, requestHash))
                    .orElseGet(() -> new Reservation(Reservation.Kind.NEW, repository.saveAndFlush(newRecord(username, key, requestHash)))));
        } catch (DataIntegrityViolationException race) { // інший запит з тим самим ключем встиг першим
            IdempotencyRecord existing = repository.findByUsernameAndIdemKey(username, key).orElseThrow(() -> race);
            return classify(existing, requestHash);
        }
    }

    public void complete(Long recordId, int status, String contentType, String body) {
        newTransaction().executeWithoutResult(tx -> repository.findById(recordId).ifPresent(r -> {
            r.setStatus(IdempotencyRecord.Status.COMPLETED);
            r.setResponseStatus(status);
            r.setResponseContentType(contentType);
            r.setResponseBody(body);
        }));
    }

    public void release(Long recordId) {
        newTransaction().executeWithoutResult(tx -> repository.deleteById(recordId));
    }

    /** Видаляє ключі, старші за TTL. Викликає заплановане завдання (ShedLock). */
    public int deleteExpired() {
        Instant before = clock.instant().minus(properties.ttl());
        Integer deleted = newTransaction().execute(tx -> repository.deleteCreatedBefore(before));
        return deleted == null ? 0 : deleted;
    }

    private static Reservation classify(IdempotencyRecord existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            return new Reservation(Reservation.Kind.MISMATCH, existing);
        }
        if (existing.getStatus() == IdempotencyRecord.Status.IN_PROGRESS) {
            return new Reservation(Reservation.Kind.IN_PROGRESS, existing);
        }
        return new Reservation(Reservation.Kind.REPLAY, existing);
    }

    private IdempotencyRecord newRecord(String username, String key, String requestHash) {
        IdempotencyRecord r = new IdempotencyRecord();
        r.setUsername(username);
        r.setIdemKey(key);
        r.setRequestHash(requestHash);
        r.setStatus(IdempotencyRecord.Status.IN_PROGRESS);
        r.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        return r;
    }
}
