package com.example.library.idempotency;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * ЛР10 — application.yml, префікс {@code library.idempotency}.
 *
 * @param paths POST-ендпоінти, що приймають Idempotency-Key
 * @param ttl   скільки зберігається відповідь (старші ключі видаляє IdempotencyKeyCleanupJob)
 */
@Validated
@ConfigurationProperties(prefix = "library.idempotency")
public record IdempotencyProperties(@NotEmpty List<String> paths, @NotNull Duration ttl) {
}
