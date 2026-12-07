package com.example.library.bookinfo.adapter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * ЛР9 — як catalog-service звертається до book-info-service (application.yml, префікс {@code library.book-info}).
 * <ul>
 *   <li>{@code transport} — enum: невідоме значення (наприклад, {@code soap}) не прив'яжеться,
 *       і застосунок НЕ СТАРТУЄ — адаптер ніколи не обирається «мовчки»;</li>
 *   <li>адреси мають значення за замовчуванням для локального запуску, у Docker — змінні оточення;</li>
 *   <li>тайм-аути й deadline обов'язкові (@NotNull) — беруться з конфігурації, а не зі стандартних значень бібліотек.</li>
 * </ul>
 */
@Validated
@ConfigurationProperties(prefix = "library.book-info")
public record BookInfoClientProperties(@NotNull Transport transport, @NotNull @Valid Http http, @NotNull @Valid Grpc grpc) {

    public enum Transport { HTTP, GRPC }

    /**
     * @param baseUrl        REST-адреса book-info-service
     * @param connectTimeout тайм-аут встановлення з'єднання
     * @param readTimeout    тайм-аут читання відповіді
     */
    public record Http(@NotBlank String baseUrl, @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {
    }

    /**
     * @param target   gRPC-адреса book-info-service (host:port)
     * @param deadline граничний час КОЖНОГО gRPC-виклику
     */
    public record Grpc(@NotBlank String target, @NotNull Duration deadline) {
    }
}
