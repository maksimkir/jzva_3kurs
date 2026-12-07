package com.example.library.order;

import com.example.library.reporting.ReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * ЛР12 — ідемпотентний PDF «Підтвердження замовлення»:
 * <ol>
 *   <li>шукаємо збережений документ (order_id, ORDER_CONFIRMATION) — є: віддаємо ЙОГО, нічого не генеруємо;</li>
 *   <li>немає: генеруємо, зберігаємо в БД (байти + SHA-256) і віддаємо;</li>
 *   <li>два перші запити одночасно: UNIQUE не дасть зберегти другий — він віддасть той, що зберіг перший.</li>
 * </ol>
 * Документ живе в БД, тому після перезапуску застосунку повертається той самий файл (той самий SHA-256).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoredDocumentService {

    /** Документ + чи щойно згенерований. */
    public record StoredDocument(byte[] content, String sha256, boolean generatedNow, java.time.Instant storedAt) {
    }

    private final OrderDocumentFileRepository files;
    private final ReportService reports;
    private final PlatformTransactionManager transactionManager;

    public StoredDocument confirmation(BookOrder order) {
        return files.findByOrderIdAndDocType(order.getId(), OrderDocumentFile.CONFIRMATION)
                .map(f -> {
                    log.info("[documents] confirmation for {} returned from storage (sha256 {})", order.getNumber(), f.getSha256());
                    return new StoredDocument(f.getContent(), f.getSha256(), false, f.getCreatedAt());
                })
                .orElseGet(() -> generateAndStore(order));
    }

    private StoredDocument generateAndStore(BookOrder order) {
        byte[] pdf = reports.confirmationPdf(order);                 // помилка -> виняток, нічого не зберігається
        OrderDocumentFile file = new OrderDocumentFile();
        file.setOrderId(order.getId());
        file.setDocType(OrderDocumentFile.CONFIRMATION);
        file.setContent(pdf);
        file.setSha256(sha256(pdf));
        file.setSizeBytes(pdf.length);
        try {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            OrderDocumentFile saved = tx.execute(status -> files.saveAndFlush(file));
            log.info("[documents] confirmation for {} generated and stored (sha256 {})", order.getNumber(), saved.getSha256());
            return new StoredDocument(saved.getContent(), saved.getSha256(), true, saved.getCreatedAt());
        } catch (DataIntegrityViolationException race) {                // паралельний запит зберіг першим
            OrderDocumentFile existing = files.findByOrderIdAndDocType(order.getId(), OrderDocumentFile.CONFIRMATION)
                    .orElseThrow(() -> race);
            return new StoredDocument(existing.getContent(), existing.getSha256(), false, existing.getCreatedAt());
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
