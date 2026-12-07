package com.example.library.audit;

import com.example.library.dto.BookDto;
import com.example.library.exception.GlobalExceptionHandler;
import com.example.library.service.BookService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** ЛР11 — Hibernate Envers: кожна версія книги, автор і час ревізії; @NotAudited-поле в історію не потрапляє. */
@SpringBootTest(classes = AuditItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BookHistoryTest {

    @DynamicPropertySource
    static void h2(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:lab11history;DB_CLOSE_DELAY=-1");
        for (String p : AuditItSupport.H2) {
            String[] kv = p.split("=", 2);
            registry.add(kv[0], () -> kv[1]);
        }
    }

    @Autowired private BookService bookService;
    @Autowired private BookHistoryService history;
    @Autowired private JdbcTemplate jdbc;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void loginAs(String user) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
    }

    private static BookDto dto(String title) {
        BookDto dto = new BookDto();
        dto.setTitle(title);
        dto.setAuthor("Martin Fowler");
        return dto;
    }

    @Test
    void createUpdateDelete_eachVersionWithAuthorAndTime() {
        loginAs("alice");
        Long id = bookService.create(dto("Refactoring")).getId();
        loginAs("bob");
        bookService.update(id, dto("Refactoring, 2nd ed."));
        loginAs("admin");
        bookService.delete(id);

        List<BookHistoryService.BookRevisionView> versions = history.history(id);

        assertThat(versions).extracting(BookHistoryService.BookRevisionView::type).containsExactly("ADD", "MOD", "DEL");
        assertThat(versions).extracting(BookHistoryService.BookRevisionView::changedBy).containsExactly("alice", "bob", "admin");
        assertThat(versions).extracting(BookHistoryService.BookRevisionView::title)
                .containsExactly("Refactoring", "Refactoring, 2nd ed.", "Refactoring, 2nd ed."); // DEL — знімок видаленого
        assertThat(versions).allSatisfy(v -> assertThat(v.changedAt()).isNotNull());
        assertThat(versions.get(0).revision()).isLessThan(versions.get(1).revision());
    }

    @Test
    void notAuditedField_rowVersion_isNotInHistoryTable() {
        List<String> columns = jdbc.queryForList("select lower(column_name) from information_schema.columns "
                + "where lower(table_name) = 'books_aud'", String.class);

        assertThat(columns).contains("title", "rev", "revtype").doesNotContain("row_version");
    }

    @Test
    void historyEndpoint_returnsVersions_and404ForUnknownBook() throws Exception {
        loginAs("alice");
        Long id = bookService.create(dto("Patterns of Enterprise Application Architecture")).getId();
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new BookHistoryController(history))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        mvc.perform(get("/api/admin/books/" + id + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("ADD"))
                .andExpect(jsonPath("$[0].changedBy").value("alice"));
        mvc.perform(get("/api/admin/books/999999/history")).andExpect(status().isNotFound());
    }
}
