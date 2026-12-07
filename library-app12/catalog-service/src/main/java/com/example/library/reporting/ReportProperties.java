package com.example.library.reporting;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.ZoneId;

/**
 * ЛР12 — application.yml, префікс {@code library.reporting}.
 *
 * @param zone            часовий пояс дат у документах (обчислюється в Java)
 * @param listMaxRows     ліміт рядків адміністративного PDF-звіту; більше -> зрозуміла помилка (422)
 * @param fontRegular     шрифт з кирилицею (classpath), вбудовується в PDF
 * @param fontBold        жирний варіант
 */
@Validated
@ConfigurationProperties(prefix = "library.reporting")
public record ReportProperties(@NotNull ZoneId zone, @Min(1) int listMaxRows,
                               @NotBlank String fontRegular, @NotBlank String fontBold) {
}
