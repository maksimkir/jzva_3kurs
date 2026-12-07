package com.example.library.importing;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

/**
 * ЛР11 — налаштування імпорту (application.yml, префікс {@code library.import}).
 *
 * @param directory каталог, з якого ДОЗВОЛЕНО імпортувати файли (ім'я файлу — лише всередині нього)
 * @param chunkSize розмір chunk-а: скільки рядків читається / обробляється / записується в одній транзакції
 * @param skipLimit скільки некоректних рядків можна пропустити; більше — job завершується FAILED
 */
@Validated
@ConfigurationProperties(prefix = "library.import")
public record BookImportProperties(@NotNull Path directory, @Min(1) int chunkSize, @Min(0) int skipLimit) {
}
