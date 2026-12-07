package com.example.library.bookinfo;

/**
 * ЛР10 — запит НЕ надсилався до book-info-service: автоматичний вимикач (circuit breaker) розімкнений
 * після серії збоїв. Окремий тип — щоб відрізняти «вимикач відхилив» від звичайного «сервіс не відповів»
 * ({@link BookInfoUnavailableException}). GlobalExceptionHandler -> 503 з поясненням і Retry-After.
 */
public class BookInfoCircuitOpenException extends RuntimeException {

    private final long retryAfterSeconds;

    public BookInfoCircuitOpenException(long retryAfterSeconds) {
        super("Сервіс даних про книги тимчасово відключено автоматичним вимикачем (circuit breaker) після серії збоїв: "
                + "запити до нього зараз не надсилаються. Спробуйте приблизно за " + retryAfterSeconds + " с.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
