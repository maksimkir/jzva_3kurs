package com.example.library.bookinfo.resilience;

import com.example.library.bookinfo.BookAvailability;
import com.example.library.bookinfo.BookInfoCircuitOpenException;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookInfoUnavailableException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.BookRating;
import com.example.library.bookinfo.PriceLookup;
import com.example.library.bookinfo.RatingLookup;
import com.example.library.bookinfo.adapter.BookInfoAdapter;
import com.example.library.bookinfo.adapter.BookInfoAdapterConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * ЛР10 — декоратор з Resilience4j на справжніх аспектах (Spring AOP + автоконфігурація Resilience4j)
 * і налаштуваннях з application.yml (часові параметри зменшено, щоб тест був швидким).
 * Транспорт (HTTP / gRPC адаптер) замінено фейком, поведінку якого задає тест.
 */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(classes = ResilientBookInfoAdapterTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "resilience4j.retry.instances.bookInfo.wait-duration=10ms",
                "resilience4j.circuitbreaker.instances.bookInfo.sliding-window-size=4",
                "resilience4j.circuitbreaker.instances.bookInfo.minimum-number-of-calls=4",
                "resilience4j.circuitbreaker.instances.bookInfo.wait-duration-in-open-state=500ms"
        })
class ResilientBookInfoAdapterTest {

    /** Фейковий транспорт: рахує виклики, поведінку задає тест. */
    static class FakeTransport implements BookInfoAdapter {
        final AtomicInteger calls = new AtomicInteger();
        volatile Supplier<RuntimeException> failure = () -> null;
        final AtomicInteger failuresLeft = new AtomicInteger(Integer.MAX_VALUE);

        private void maybeFail() {
            calls.incrementAndGet();
            RuntimeException e = failure.get();
            if (e != null && failuresLeft.getAndDecrement() > 0) {
                throw e;
            }
        }

        @Override
        public BookRating findRating(String isbn) {
            maybeFail();
            return new BookRating(isbn, 4.7, 1520);
        }

        @Override
        public BookAvailability findAvailability(String isbn) {
            maybeFail();
            return new BookAvailability(isbn, 3, 7);
        }

        @Override
        public BookPrice findPrice(String isbn) {
            maybeFail();
            return new BookPrice(isbn, new BigDecimal("899.00"), "UAH");
        }
    }

    @SpringBootConfiguration
    @ImportAutoConfiguration({AopAutoConfiguration.class, CircuitBreakerAutoConfiguration.class, RetryAutoConfiguration.class})
    @Import({ResilientBookInfoAdapter.class, ResilienceEventLogging.class})
    static class App {
        @Bean(BookInfoAdapterConfig.TRANSPORT_BEAN)
        FakeTransport fakeTransport() {
            return new FakeTransport();
        }
    }

    @Autowired private RatingLookup ratings;
    @Autowired private PriceLookup prices;
    @Autowired private FakeTransport transport;
    @Autowired private CircuitBreakerRegistry registry;

    private CircuitBreaker circuitBreaker() {
        return registry.circuitBreaker(ResilientBookInfoAdapter.BOOK_INFO);
    }

    @BeforeEach
    void reset() {
        circuitBreaker().reset();
        transport.calls.set(0);
        transport.failure = () -> null;
        transport.failuresLeft.set(Integer.MAX_VALUE);
    }

    private static BookInfoUnavailableException unavailable() {
        return new BookInfoUnavailableException("book-info-service недоступний (test)", null);
    }

    @Test
    void portsAreServedByDecorator_controllersDoNotSeeResilience4j() {
        assertThat(AopUtils.getTargetClass(ratings)).isEqualTo(ResilientBookInfoAdapter.class);
        assertThat(AopUtils.isAopProxy(ratings)).isTrue();
    }

    // ---------- Retry ----------
    @Test
    void transientFailure_isRetried_andEachRetryIsLogged(CapturedOutput output) {
        transport.failure = ResilientBookInfoAdapterTest::unavailable;
        transport.failuresLeft.set(2); // 2 збої, третя спроба успішна

        BookRating rating = ratings.findRating("9780132350884");

        assertThat(rating.votes()).isEqualTo(1520);
        assertThat(transport.calls).hasValue(3);
        assertThat(output).contains("retry 'bookInfo': attempt #1 failed").contains("retry 'bookInfo': attempt #2 failed");
    }

    @Test
    void notFound_isNotRetried_andDoesNotOpenCircuit() {
        transport.failure = () -> BookInfoNotFoundException.forIsbn("0000000000");

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> prices.findPrice("0000000000")).isInstanceOf(BookInfoNotFoundException.class);
        }

        assertThat(transport.calls).hasValue(10);                                  // жодного повтору
        assertThat(circuitBreaker().getState()).isEqualTo(CircuitBreaker.State.CLOSED); // не збій
    }

    // ---------- Circuit breaker + fallback ----------
    @Test
    void repeatedFailures_openCircuit_thenCallsRejectedWithoutReachingServiceB(CapturedOutput output) {
        transport.failure = ResilientBookInfoAdapterTest::unavailable;

        // 2 виклики x 3 спроби = 6 збоїв >= мінімум 4 у вікні -> OPEN
        assertThatThrownBy(() -> ratings.findRating("1")).isInstanceOf(BookInfoUnavailableException.class);
        assertThatThrownBy(() -> ratings.findRating("1")).isInstanceOfAny(BookInfoUnavailableException.class,
                BookInfoCircuitOpenException.class);
        assertThat(circuitBreaker().getState()).isEqualTo(CircuitBreaker.State.OPEN);
        int callsWhenOpened = transport.calls.get();

        assertThatThrownBy(() -> prices.findPrice("1"))
                .isInstanceOf(BookInfoCircuitOpenException.class)  // власний виняток, не BookInfoUnavailableException
                .hasMessageContaining("circuit breaker");
        assertThat(transport.calls).hasValue(callsWhenOpened);     // до сервісу B виклик не дійшов
        assertThat(output).contains("circuit breaker 'bookInfo': CLOSED -> OPEN");
    }

    @Test
    void afterWaitInOpenState_trialCallsSucceed_andCircuitClosesAgain(CapturedOutput output) {
        circuitBreaker().transitionToOpenState();
        transport.failure = () -> null; // сервіс B «ожив»

        await().atMost(Duration.ofSeconds(3))
                .until(() -> circuitBreaker().getState() == CircuitBreaker.State.HALF_OPEN);
        ratings.findRating("1"); // пробний запит 1
        ratings.findRating("1"); // пробний запит 2

        assertThat(circuitBreaker().getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(output).contains("OPEN -> HALF_OPEN").contains("HALF_OPEN -> CLOSED");
    }

    @Test
    void failedTrialCall_reopensCircuit() {
        circuitBreaker().transitionToOpenState();
        circuitBreaker().transitionToHalfOpenState();
        transport.failure = ResilientBookInfoAdapterTest::unavailable;
        transport.failuresLeft.set(Integer.MAX_VALUE);

        assertThatThrownBy(() -> ratings.findRating("1")).isInstanceOfAny(BookInfoUnavailableException.class,
                BookInfoCircuitOpenException.class);

        assertThat(circuitBreaker().getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
}
