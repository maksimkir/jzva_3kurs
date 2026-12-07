package com.example.library.idempotency;

import com.example.library.audit.AuditableEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * ЛР10 — один ключ ідемпотентності конкретного користувача.
 * IN_PROGRESS — запит обробляється; COMPLETED — відповідь збережена і віддається на повтори.
 * ЛР11: audit fields (хто й коли створив / змінив) — з AuditableEntity.
 */
@Entity
@Table(name = "idempotency_keys")
@Getter
@Setter
@NoArgsConstructor
public class IdempotencyRecord extends AuditableEntity {

    public enum Status { IN_PROGRESS, COMPLETED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String username;

    @Column(name = "idem_key", nullable = false)
    private String idemKey;

    /** SHA-256 від методу, шляху і тіла запиту: той самий ключ з іншим запитом -> 422. */
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "response_status")
    private Integer responseStatus;

    @Column(name = "response_content_type")
    private String responseContentType;

    @Column(name = "response_body", length = 20000)
    private String responseBody;
}
