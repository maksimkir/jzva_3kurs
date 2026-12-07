package com.example.library.audit;

import com.example.library.dto.BookDto;
import com.example.library.entity.Book;
import com.example.library.entity.CatalogReport;
import com.example.library.report.CatalogReportService;
import com.example.library.report.ReportPeriod;
import com.example.library.repository.BookRepository;
import com.example.library.service.BookService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР11 — Spring Data auditing: createdAt / createdBy / updatedAt / updatedBy з SecurityContext
 * і сценарій, коли користувача немає (-> "system").
 */
@SpringBootTest(classes = AuditItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AuditingTest {

    @DynamicPropertySource
    static void h2(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:lab11audit;DB_CLOSE_DELAY=-1");
        for (String p : AuditItSupport.H2) {
            String[] kv = p.split("=", 2);
            registry.add(kv[0], () -> kv[1]);
        }
    }

    @Autowired private BookService bookService;
    @Autowired private BookRepository books;
    @Autowired private CatalogReportService reports;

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
        dto.setAuthor("Michael Nygard");
        return dto;
    }

    @Test
    void create_fillsAllFourFieldsFromSecurityContext() {
        loginAs("alice");

        BookDto created = bookService.create(dto("Release It!"));

        Book book = books.findById(created.getId()).orElseThrow();
        assertThat(book.getCreatedBy()).isEqualTo("alice");
        assertThat(book.getUpdatedBy()).isEqualTo("alice");
        assertThat(book.getCreatedAt()).isNotNull();
        assertThat(book.getUpdatedAt()).isEqualTo(book.getCreatedAt());
        assertThat(created.getCreatedBy()).isEqualTo("alice"); // видно і в API (BookDto, лише читання)
    }

    @Test
    void updateByAnotherUser_changesOnlyUpdatedFields() throws InterruptedException {
        loginAs("alice");
        Long id = bookService.create(dto("Release It!")).getId();
        Thread.sleep(5);

        loginAs("bob");
        bookService.update(id, dto("Release It! 2nd ed."));

        Book book = books.findById(id).orElseThrow();
        assertThat(book.getCreatedBy()).isEqualTo("alice");
        assertThat(book.getUpdatedBy()).isEqualTo("bob");
        assertThat(book.getUpdatedAt()).isAfter(book.getCreatedAt());
    }

    @Test
    void noUserInSecurityContext_auditorIsSystem() {
        SecurityContextHolder.clearContext(); // як у Quartz / @Scheduled / при старті

        Book book = books.findById(bookService.create(dto("No user")).getId()).orElseThrow();

        assertThat(book.getCreatedBy()).isEqualTo(CurrentAuditor.SYSTEM);
    }

    @Test
    void anonymousUser_auditorIsSystem() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("key", "anonymousUser",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertThat(CurrentAuditor.resolve()).isEqualTo(CurrentAuditor.SYSTEM);
    }

    @Test
    void catalogReportFromScheduledJob_isCreatedBySystem() {
        SecurityContextHolder.clearContext();

        CatalogReport report = reports.generate(ReportPeriod.DAILY, 3);

        assertThat(report.getCreatedBy()).isEqualTo(CurrentAuditor.SYSTEM);
        assertThat(report.getCreatedAt()).isNotNull();
    }

    @Test
    void seedRowsCreatedBeforeAuditing_areMarkedAsMigration() {
        Book seed = books.findFirstByIsbn("9780132350884").orElseThrow();

        assertThat(seed.getCreatedBy()).isEqualTo("migration");
    }
}
