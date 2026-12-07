package com.example.library.idempotency;

import com.example.library.config.TimeConfig;
import com.example.library.dto.BookDto;
import com.example.library.entity.Book;
import com.example.library.mapper.BookMapperImpl;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР10 — Idempotency-Key на POST /api/books: справжній фільтр, сервіс, JPA + Liquibase (H2) і BookService.
 * Контролер — тестова копія створення книги з можливістю «впасти» 500-кою.
 */
@SpringBootTest(classes = IdempotencyFilterTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:lab10idem;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
class IdempotencyFilterTest {

    @RestController
    static class CreateBookController {
        final BookService books;
        final AtomicBoolean failNext = new AtomicBoolean();

        CreateBookController(BookService books) {
            this.books = books;
        }

        @PostMapping("/api/books")
        ResponseEntity<?> create(@RequestBody BookDto dto) {
            if (failNext.getAndSet(false)) {
                return ResponseEntity.status(503).body("{\"detail\":\"temporary failure\"}");
            }
            return ResponseEntity.status(201).body(books.create(dto));
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = QuartzAutoConfiguration.class)
    @EntityScan(basePackageClasses = {Book.class, IdempotencyRecord.class})
    @EnableJpaRepositories(basePackageClasses = {BookRepository.class, IdempotencyRecordRepository.class})
    @EnableConfigurationProperties(IdempotencyProperties.class)
    @Import({BookService.class, BookMapperImpl.class, IdempotencyService.class, IdempotencyFilter.class, TimeConfig.class,
            CreateBookController.class})
    static class App {
    }

    @Autowired private IdempotencyFilter filter;
    @Autowired private IdempotencyService service;
    @Autowired private CreateBookController controller;
    @Autowired private BookRepository books;
    @Autowired private IdempotencyRecordRepository records;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).addFilters(filter).build();
        records.deleteAll();
        books.deleteAll();
    }

    @AfterEach
    void clearUser() {
        SecurityContextHolder.clearContext();
    }

    private ResultActions createBook(String user, String key, String title) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, "n/a", List.of()));
        var request = post("/api/books").contentType("application/json")
                .content("{\"title\":\"" + title + "\",\"author\":\"Michael Nygard\"}");
        if (key != null) {
            request.header(IdempotencyFilter.HEADER, key);
        }
        return mvc.perform(request);
    }

    @Test
    void sameKeyTwice_secondGetsStoredResponse_andBookIsCreatedOnce() throws Exception {
        MvcResult first = createBook("alice", "key-1", "Release It!").andExpect(status().isCreated()).andReturn();
        MvcResult second = createBook("alice", "key-1", "Release It!")
                .andExpect(status().isCreated())
                .andExpect(header().string(IdempotencyFilter.REPLAYED_HEADER, "true"))
                .andReturn();

        assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(first.getResponse().getHeader(IdempotencyFilter.REPLAYED_HEADER)).isNull();
        assertThat(books.count()).isEqualTo(1);
    }

    @Test
    void sameKeyFromTwoUsers_areTwoSeparateRequests() throws Exception {
        createBook("alice", "shared-key", "Release It!").andExpect(status().isCreated());
        createBook("bob", "shared-key", "Release It!")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER));

        assertThat(books.count()).isEqualTo(2);
    }

    @Test
    void withoutHeader_worksAsUsual() throws Exception {
        createBook("alice", null, "Release It!").andExpect(status().isCreated());
        createBook("alice", null, "Release It!").andExpect(status().isCreated());

        assertThat(books.count()).isEqualTo(2);
        assertThat(records.count()).isZero();
    }

    @Test
    void response5xx_isNotStored_soRetryWithSameKeyIsProcessed() throws Exception {
        controller.failNext.set(true);

        createBook("alice", "key-5xx", "Release It!").andExpect(status().isServiceUnavailable());
        assertThat(records.count()).isZero();

        createBook("alice", "key-5xx", "Release It!")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER));
        assertThat(books.count()).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentBody_isRejectedWith422() throws Exception {
        createBook("alice", "key-2", "Release It!").andExpect(status().isCreated());

        createBook("alice", "key-2", "Another book").andExpect(status().isUnprocessableEntity());

        assertThat(books.count()).isEqualTo(1);
    }

    @Test
    void keyStillInProgress_returns409() throws Exception {
        String body = "{\"title\":\"Release It!\",\"author\":\"Michael Nygard\"}";
        service.reserve("alice", "key-3", IdempotencyFilter.hash("POST", "/api/books", body.getBytes()));

        createBook("alice", "key-3", "Release It!").andExpect(status().isConflict());
        assertThat(books.count()).isZero();
    }

    @Test
    void deleteExpired_removesKeysOlderThanTtl() {
        IdempotencyRecord old = service.reserve("alice", "old", "h").record();
        // ЛР11: created_at — audit field (updatable = false), через JPA його не змінити — «старимо» запис SQL-ом
        jdbc.update("update idempotency_keys set created_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minus(25, ChronoUnit.HOURS)), old.getId());
        service.reserve("alice", "fresh", "h");

        assertThat(service.deleteExpired()).isEqualTo(1);
        assertThat(records.findByUsernameAndIdemKey("alice", "fresh")).isPresent();
    }
}
