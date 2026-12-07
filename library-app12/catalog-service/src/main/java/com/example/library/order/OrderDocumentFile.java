package com.example.library.order;

import com.example.library.audit.AuditableEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * ЛР12 — ЗБЕРЕЖЕНИЙ PDF (підтвердження замовлення). Згенерований один раз, далі віддається саме він —
 * навіть після перезапуску сервісу. UNIQUE(order_id, doc_type): двох примірників одного документа не буває.
 */
@Entity
@Table(name = "order_documents")
@Getter
@Setter
@NoArgsConstructor
public class OrderDocumentFile extends AuditableEntity {

    public static final String CONFIRMATION = "ORDER_CONFIRMATION";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "doc_type", nullable = false, length = 30)
    private String docType;

    @Column(name = "content", nullable = false)
    private byte[] content;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;
}
