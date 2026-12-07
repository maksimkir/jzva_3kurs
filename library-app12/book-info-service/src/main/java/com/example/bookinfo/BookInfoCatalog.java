package com.example.bookinfo;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * ЛР9 — дані, якими ВОЛОДІЄ book-info-service (сервіс B): рейтинг, наявність у партнерів і ціна книги.
 * Ключ — ISBN. Книги, якої тут немає, «не знайдено» (REST 404 / gRPC NOT_FOUND).
 * Для лаби — у пам'яті; перші два ISBN — книги, які Liquibase додає в catalog-service.
 */
@Component
public class BookInfoCatalog {

    /** Запис про книгу. Ціна — у копійках (без похибок double). */
    public record Entry(String isbn, double average, int votes, int partnerLibraries, int copies,
                        long priceMinor, String currency) {
    }

    private final Map<String, Entry> entries = Map.of(
            "9780132350884", new Entry("9780132350884", 4.7, 1520, 3, 7, 89900, "UAH"),   // Clean Code
            "9780134685991", new Entry("9780134685991", 4.8, 980, 2, 4, 115000, "UAH"),   // Effective Java
            "9781680502398", new Entry("9781680502398", 4.6, 410, 1, 2, 74900, "UAH"),    // Release It!
            "9780134757599", new Entry("9780134757599", 4.5, 640, 4, 9, 99900, "UAH"),    // Refactoring
            "9780321125217", new Entry("9780321125217", 4.4, 530, 0, 0, 129900, "UAH"),   // Domain-Driven Design
            "9781449373320", new Entry("9781449373320", 4.9, 2210, 5, 12, 109900, "UAH")  // Designing Data-Intensive Apps
    );

    public Optional<Entry> find(String isbn) {
        return Optional.ofNullable(isbn).map(entries::get);
    }
}
