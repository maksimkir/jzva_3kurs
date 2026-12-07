package com.example.bookinfo;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ЛР9 — дані сервісу B і помилка «не знайдено». */
class BookInfoServiceTest {

    private final BookInfoService service = new BookInfoService(new BookInfoCatalog(), new LatencySimulator(0));

    @Test
    void knownIsbn_returnsRatingAvailabilityAndPrice() {
        assertThat(service.rating("9780132350884").average()).isEqualTo(4.7);
        assertThat(service.availability("9780132350884").copies()).isEqualTo(7);
        assertThat(service.price("9780132350884").amount()).isEqualByComparingTo(new BigDecimal("899.00"));
        assertThat(service.price("9780132350884").currency()).isEqualTo("UAH");
    }

    @Test
    void unknownOrNullIsbn_throwsNotFound() {
        assertThatThrownBy(() -> service.rating("0000000000")).isInstanceOf(BookInfoNotFoundException.class)
                .hasMessageContaining("0000000000");
        assertThatThrownBy(() -> service.price(null)).isInstanceOf(BookInfoNotFoundException.class);
    }

    @Test
    void latencySimulator_positiveDelay_completes() {
        new LatencySimulator(1).simulate();
    }
}
