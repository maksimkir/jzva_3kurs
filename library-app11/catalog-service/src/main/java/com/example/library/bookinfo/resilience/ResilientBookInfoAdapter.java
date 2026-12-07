package com.example.library.bookinfo.resilience;

import com.example.library.bookinfo.BookAvailability;
import com.example.library.bookinfo.BookInfoCircuitOpenException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.BookRating;
import com.example.library.bookinfo.adapter.BookInfoAdapter;
import com.example.library.bookinfo.adapter.BookInfoAdapterConfig;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * ЛР10 — ДЕКОРАТОР портів RatingLookup / AvailabilityLookup / PriceLookup з Resilience4j.
 * <p>
 * Реалізує той самий інтерфейс, що й адаптери ЛР9, і огортає обраний адаптер (HTTP або gRPC).
 * {@code @Primary} — тому контролери й сервіси отримують саме його і не знають про Resilience4j.
 * <p>
 * Порядок (за замовчуванням у Resilience4j): Retry( CircuitBreaker( виклик ) ).
 * <ul>
 *   <li>{@code @Retry} — повторює лише тимчасові збої ({@code BookInfoUnavailableException});
 *       «не знайдено» і «вимикач відхилив» не повторюються (application.yml, retry-exceptions / ignore-exceptions);</li>
 *   <li>{@code @CircuitBreaker} — після порогу збоїв розмикається і відхиляє виклики, не доходячи до сервісу B;
 *       «не знайдено» не вважається збоєм;</li>
 *   <li>fallback — лише для {@link CallNotPermittedException} («вимикач відхилив») -> {@link BookInfoCircuitOpenException};
 *       інші винятки проходять без змін.</li>
 * </ul>
 * Усі числа (спроби, очікування, вікно, поріг, час розімкнення, пробні запити) — у application.yml, resilience4j.*.
 */
@Slf4j
@Primary
@Component
public class ResilientBookInfoAdapter implements BookInfoAdapter {

    public static final String BOOK_INFO = "bookInfo";

    private final BookInfoAdapter delegate;
    private final CircuitBreakerRegistry circuitBreakers;

    public ResilientBookInfoAdapter(@Qualifier(BookInfoAdapterConfig.TRANSPORT_BEAN) BookInfoAdapter delegate,
                                    CircuitBreakerRegistry circuitBreakers) {
        this.delegate = delegate;
        this.circuitBreakers = circuitBreakers;
    }

    @Override
    @Retry(name = BOOK_INFO)
    @CircuitBreaker(name = BOOK_INFO, fallbackMethod = "ratingRejected")
    public BookRating findRating(String isbn) {
        return delegate.findRating(isbn);
    }

    @Override
    @Retry(name = BOOK_INFO)
    @CircuitBreaker(name = BOOK_INFO, fallbackMethod = "availabilityRejected")
    public BookAvailability findAvailability(String isbn) {
        return delegate.findAvailability(isbn);
    }

    @Override
    @Retry(name = BOOK_INFO)
    @CircuitBreaker(name = BOOK_INFO, fallbackMethod = "priceRejected")
    public BookPrice findPrice(String isbn) {
        return delegate.findPrice(isbn);
    }

    // ---------- fallback: викликаються ЛИШЕ для CallNotPermittedException (вимикач розімкнений) ----------

    private BookRating ratingRejected(String isbn, CallNotPermittedException e) {
        throw rejected("rating", isbn);
    }

    private BookAvailability availabilityRejected(String isbn, CallNotPermittedException e) {
        throw rejected("availability", isbn);
    }

    private BookPrice priceRejected(String isbn, CallNotPermittedException e) {
        throw rejected("price", isbn);
    }

    private BookInfoCircuitOpenException rejected(String operation, String isbn) {
        long waitMs = circuitBreakers.circuitBreaker(BOOK_INFO).getCircuitBreakerConfig()
                .getWaitIntervalFunctionInOpenState().apply(1);
        log.warn("[resilience] circuit breaker '{}' is OPEN — {} for isbn {} rejected without calling book-info-service",
                BOOK_INFO, operation, isbn);
        return new BookInfoCircuitOpenException(Math.max(1, waitMs / 1000));
    }
}
