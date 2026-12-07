package com.example.library.async;

import com.example.library.entity.Book;
import com.example.library.bookinfo.AvailabilityLookup;
import com.example.library.bookinfo.BookAvailability;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookRating;
import com.example.library.bookinfo.RatingLookup;
import com.example.library.external.ExternalBookInfoClient;
import com.example.library.mapper.BookMapperImpl;
import com.example.library.report.BookReportService;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.mockito.Mockito;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;

/**
 * Мінімальний Spring-контекст для тестів ЛР5: РЕАЛЬНИЙ AsyncConfig (@EnableAsync + наш ThreadPoolTaskExecutor),
 * реальні async-біни, а інший сервіс (ЛР7: book-info-service) — фейк,
 * поведінку яких керує тест (latch/barrier замість Thread.sleep).
 * Без БД, Keycloak і @SpringBootTest. AsyncProperties кожен тестовий клас задає сам.
 */
@Configuration
@Import(AsyncConfig.class)
class AsyncTestBeans {

    /** Затримка, поведінку якої задає тест; запам'ятовує, в якому потоці виконувалась кожна операція. */
    static class ControllableLatency {
        final Map<String, String> threads = new ConcurrentHashMap<>();
        volatile Consumer<String> behavior = op -> { };

        void simulate(String operation) {
            threads.put(operation, Thread.currentThread().getName());
            behavior.accept(operation);
        }
    }

    /**
     * Фейковий book-info-service за ПОРТАМИ ЛР9: керована затримка; ISBN, що починається з "000", —
     * «не знайдено» в сервісі рейтингів (як NOT_FOUND / 404 у справжніх адаптерах).
     */
    static class FakeBookInfoPorts implements RatingLookup, AvailabilityLookup {
        private final ControllableLatency latency;

        FakeBookInfoPorts(ControllableLatency latency) {
            this.latency = latency;
        }

        @Override
        public BookRating findRating(String isbn) {
            latency.simulate("ratings API");
            if (isbn.startsWith("000")) {
                throw BookInfoNotFoundException.forIsbn(isbn);
            }
            return new BookRating(isbn, 4.2, 100);
        }

        @Override
        public BookAvailability findAvailability(String isbn) {
            latency.simulate("partner libraries API");
            return new BookAvailability(isbn, 3, 7);
        }
    }


    static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                throw new IllegalStateException("test gate was not released in 5 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Bean
    LoggingAsyncUncaughtExceptionHandler uncaughtHandler() {
        return new LoggingAsyncUncaughtExceptionHandler();
    }

    @Bean
    ControllableLatency latency() {
        return new ControllableLatency();
    }

    @Bean
    ExternalBookInfoClient externalBookInfoClient(ControllableLatency latency) {
        FakeBookInfoPorts ports = new FakeBookInfoPorts(latency);
        return new ExternalBookInfoClient(ports, ports);
    }

    @Bean
    BookRepository bookRepository() {
        BookRepository repository = Mockito.mock(BookRepository.class);
        Mockito.when(repository.save(any(Book.class))).thenAnswer(inv -> {
            Book book = inv.getArgument(0);
            book.setId(1L);
            return book;
        });
        return repository;
    }

    @Bean
    BookService bookService(BookRepository repository) {
        return new BookService(repository, new BookMapperImpl(), Mockito.mock(ApplicationEventPublisher.class));
    }

    @Bean
    BookReportService bookReportService(BookService bookService, ExternalBookInfoClient client, AsyncProperties properties) {
        return new BookReportService(bookService, client, properties);
    }
}
