package com.example.library.audit;

import com.example.library.config.TimeConfig;
import com.example.library.entity.Book;
import com.example.library.idempotency.IdempotencyRecord;
import com.example.library.idempotency.IdempotencyRecordRepository;
import com.example.library.importing.BookImportJobConfig;
import com.example.library.importing.BookImportProcessor;
import com.example.library.importing.BookImportProperties;
import com.example.library.importing.BookImportService;
import com.example.library.importing.BookImportSkipListener;
import com.example.library.importing.BookImportWriter;
import com.example.library.importing.ImportIdentityListener;
import com.example.library.mapper.BookMapperImpl;
import com.example.library.report.CatalogReportService;
import com.example.library.repository.BookRepository;
import com.example.library.scheduling.SchedulingProperties;
import com.example.library.service.BookService;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Мінімальний Spring Boot застосунок для тестів ЛР11: справжні JPA + Liquibase + Envers + Spring Batch (H2 або PostgreSQL),
 * auditing, сервіси книг / звітів / імпорту. Без web / security filter chain / Keycloak / Quartz.
 */
public final class AuditItSupport {

    private AuditItSupport() {
    }

    public static final String[] H2 = {
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.datasource.driver-class-name=org.h2.Driver",
    };

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = QuartzAutoConfiguration.class)
    @EntityScan(basePackageClasses = {Book.class, IdempotencyRecord.class})
    @EnableJpaRepositories(basePackageClasses = {BookRepository.class, IdempotencyRecordRepository.class})
    @EnableConfigurationProperties({BookImportProperties.class, SchedulingProperties.class})
    @Import({AuditingConfig.class, TimeConfig.class, BookService.class, BookMapperImpl.class, BookHistoryService.class,
            CatalogReportService.class, BookImportJobConfig.class, BookImportProcessor.class, BookImportWriter.class,
            BookImportSkipListener.class, ImportIdentityListener.class, BookImportService.class})
    public static class App {
    }
}
