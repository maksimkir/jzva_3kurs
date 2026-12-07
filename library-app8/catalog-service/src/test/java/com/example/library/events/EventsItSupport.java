package com.example.library.events;

import com.example.library.entity.Book;
import com.example.library.mapper.BookMapperImpl;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Мінімальний Spring Boot застосунок для тестів ЛР8: справжні транзакції, JPA і Liquibase на H2,
 * справжній BookService і BookEventRelay. Без web / security / Keycloak / Quartz.
 */
final class EventsItSupport {

    private EventsItSupport() {
    }

    static final String[] H2 = {
            "spring.datasource.username=sa",
            "spring.datasource.password=",
            "spring.datasource.driver-class-name=org.h2.Driver",
    };

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = QuartzAutoConfiguration.class)
    @EntityScan(basePackageClasses = Book.class)
    @EnableJpaRepositories(basePackageClasses = BookRepository.class)
    @Import({BookService.class, BookMapperImpl.class, BookEventRelay.class, BookEventsRabbitConfig.class})
    static class App {
    }
}
