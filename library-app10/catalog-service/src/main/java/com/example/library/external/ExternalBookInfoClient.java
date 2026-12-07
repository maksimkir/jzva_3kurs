package com.example.library.external;

import com.example.library.async.AsyncConfig;
import com.example.library.bookinfo.AvailabilityLookup;
import com.example.library.bookinfo.BookAvailability;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookRating;
import com.example.library.bookinfo.RatingLookup;
import com.example.library.common.bookinfo.AvailabilityInfo;
import com.example.library.common.bookinfo.RatingInfo;
import com.example.library.dto.BookDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

/**
 * ЛР5, повільні побічні ефекти №2 і №3 — два НЕЗАЛЕЖНІ виклики зовнішнього сервісу (~1 с кожен).
 * Обидва методи — @Async і повертають CompletableFuture, тому викликаючий код (BookReportService)
 * запускає їх паралельно і об'єднує через thenCombine: разом ~1 с замість ~2 с.
 * <p>
 * ЛР7: «зовнішній сервіс» тепер справжній окремий процес — book-info-service (порт 8082).
 * ЛР9: виклик іде через порти {@link RatingLookup} / {@link AvailabilityLookup} (HTTP або gRPC — за конфігурацією).
 * Помилка порту (не знайдено / недоступно) стає fallback-значенням у звіті (exceptionally в BookReportService).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExternalBookInfoClient {

    private final RatingLookup ratings;
    private final AvailabilityLookup availability;

    @Async(AsyncConfig.EXECUTOR)
    public CompletableFuture<RatingInfo> fetchRating(BookDto book) {
        log.info("[external] rating lookup for '{}' in thread {}", book.getTitle(), Thread.currentThread().getName());
        BookRating rating = ratings.findRating(isbnOf(book));
        return CompletableFuture.completedFuture(RatingInfo.of(rating.average(), rating.votes()));
    }

    @Async(AsyncConfig.EXECUTOR)
    public CompletableFuture<AvailabilityInfo> fetchAvailability(BookDto book) {
        log.info("[external] availability lookup for '{}' in thread {}", book.getTitle(), Thread.currentThread().getName());
        BookAvailability info = availability.findAvailability(isbnOf(book));
        return CompletableFuture.completedFuture(AvailabilityInfo.of(info.partnerLibraries(), info.copies()));
    }

    private static String isbnOf(BookDto book) {
        if (book.getIsbn() == null || book.getIsbn().isBlank()) {
            throw BookInfoNotFoundException.noIsbn(book.getId());
        }
        return book.getIsbn();
    }
}
