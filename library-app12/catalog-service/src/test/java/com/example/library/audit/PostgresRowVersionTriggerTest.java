package com.example.library.audit;

import com.example.library.dto.BookDto;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР11, завдання 14 — версіонування засобами PostgreSQL (функції + тригери з changeset 011).
 * Справжній PostgreSQL у Docker (Testcontainers); без Docker тест пропускається.
 * Заодно перевіряє, що всі міграції (Envers, Spring Batch, аудит) проходять на PostgreSQL.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = AuditItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PostgresRowVersionTriggerTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private BookService bookService;
    @Autowired private BookRepository books;
    @Autowired private JdbcTemplate jdbc;

    private static BookDto dto(String title) {
        BookDto dto = new BookDto();
        dto.setTitle(title);
        dto.setAuthor("Eric Evans");
        return dto;
    }

    @Test
    void everyUpdateBumpsRowVersion_andOldVersionIsKeptByTrigger() {
        Long id = bookService.create(dto("Domain-Driven Design")).getId();
        assertThat(books.findById(id).orElseThrow().getRowVersion()).isEqualTo(1);

        bookService.update(id, dto("Domain-Driven Design (2003)"));
        bookService.update(id, dto("Domain-Driven Design: Tackling Complexity"));
        assertThat(books.findById(id).orElseThrow().getRowVersion()).isEqualTo(3);

        // тригер працює незалежно від застосунку — навіть для прямого SQL
        jdbc.update("update books set description = 'changed by SQL' where id = ?", id);
        assertThat(jdbc.queryForObject("select row_version from books where id = ?", Long.class, id)).isEqualTo(4);

        bookService.delete(id);
        List<Map<String, Object>> versions = jdbc.queryForList(
                "select row_version, operation, title from books_db_versions where book_id = ? order by version_id", id);
        assertThat(versions).extracting(v -> v.get("row_version")).containsExactly(1L, 2L, 3L, 4L);
        assertThat(versions).extracting(v -> v.get("operation")).containsExactly("UPDATE", "UPDATE", "UPDATE", "DELETE");
        assertThat(versions.get(0).get("title")).isEqualTo("Domain-Driven Design");
    }
}
