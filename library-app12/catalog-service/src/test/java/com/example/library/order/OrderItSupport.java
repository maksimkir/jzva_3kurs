package com.example.library.order;

import com.example.library.audit.AuditingConfig;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.PriceLookup;
import com.example.library.config.TimeConfig;
import com.example.library.entity.Book;
import com.example.library.idempotency.IdempotencyRecord;
import com.example.library.mapper.BookMapperImpl;
import com.example.library.reporting.BookCsvExporter;
import com.example.library.reporting.DocumentFactory;
import com.example.library.reporting.PdfRenderer;
import com.example.library.reporting.ReportFonts;
import com.example.library.reporting.ReportProperties;
import com.example.library.reporting.ReportService;
import com.example.library.reporting.TemplateRenderer;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.math.BigDecimal;
import java.util.Map;

/** Мінімальний застосунок для тестів ЛР12: JPA + Liquibase (H2), замовлення, звіти; ціни — фейковий PriceLookup. */
public final class OrderItSupport {

    private OrderItSupport() {
    }

    /** Ціни «book-info-service»: перші дві книги з seed-даних; інші ISBN — «не знайдено». */
    static class FakePrices implements PriceLookup {
        private final Map<String, String> prices = Map.of("9780132350884", "899.00", "9780134685991", "1150.00");

        @Override
        public BookPrice findPrice(String isbn) {
            String price = prices.get(isbn);
            if (price == null) {
                throw BookInfoNotFoundException.forIsbn(isbn);
            }
            return new BookPrice(isbn, new BigDecimal(price), "UAH");
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = QuartzAutoConfiguration.class)
    @EntityScan(basePackageClasses = {Book.class, IdempotencyRecord.class, BookOrder.class})
    @EnableJpaRepositories(basePackageClasses = {BookRepository.class, BookOrderRepository.class})
    @EnableConfigurationProperties({OrderProperties.class, ReportProperties.class})
    @Import({AuditingConfig.class, TimeConfig.class, BookService.class, BookMapperImpl.class, OrderService.class,
            StoredDocumentService.class, ReportService.class, DocumentFactory.class, TemplateRenderer.class,
            PdfRenderer.class, ReportFonts.class, BookCsvExporter.class})
    public static class App {
        @Bean
        PriceLookup fakePrices() {
            return new FakePrices();
        }
    }
}
