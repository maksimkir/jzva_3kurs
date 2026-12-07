package com.example.library.importing;

import com.example.library.audit.AuditItSupport;
import com.example.library.audit.BookHistoryService;
import com.example.library.entity.Book;
import com.example.library.exception.GlobalExceptionHandler;
import com.example.library.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР11 — Spring Batch імпорт CSV на справжніх JPA / Liquibase / Envers / Batch (H2).
 * chunk-size = 2 (з конфігурації), skip-limit = 10.
 */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(classes = AuditItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "library.import.chunk-size=2")
class BookImportJobTest {

    static final Path IMPORT_DIR;

    static {
        try {
            IMPORT_DIR = Files.createTempDirectory("lab11-imports");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:lab11import;DB_CLOSE_DELAY=-1");
        for (String p : AuditItSupport.H2) {
            String[] kv = p.split("=", 2);
            registry.add(kv[0], () -> kv[1]);
        }
        registry.add("library.import.directory", IMPORT_DIR::toString);
    }

    /** Рядок 2: без змін (seed) -> filter; 3: оновлення; 4, 8: нові; 5, 6, 9: правила -> skip; 7: зайва колонка -> skip. */
    static final String BOOKS_CSV = """
            title,author,isbn,publishedYear,description
            Clean Code,Robert C. Martin,9780132350884,2008,A handbook of agile software craftsmanship
            Effective Java,Joshua Bloch,9780134685991,2018,Updated description from the import
            Release It!,Michael Nygard,9781680502398,2018,Design and deploy production-ready software
            ,Anonymous,,,
            Bad Year,Someone,,abc,
            Too,Many,Columns,2000,x,EXTRA
            Refactoring,Martin Fowler,9780134757599,2018,"Improving the design, of existing code"
            Domain-Driven Design,Eric Evans,123,2003,
            """;

    @Autowired private BookImportService imports;
    @Autowired private BookRepository books;
    @Autowired private BookHistoryService history;
    @Autowired private JobExplorer explorer;

    private static void write(String name, String content) throws IOException {
        Files.writeString(IMPORT_DIR.resolve(name), content);
    }

    private BookImportService.ImportStatus runToEnd(String file, boolean force) {
        Long id = imports.start(file, force, "admin").executionId();
        await().atMost(Duration.ofSeconds(20)).until(() -> {
            String s = imports.status(id).status();
            return s.equals("COMPLETED") || s.equals("FAILED");
        });
        return imports.status(id);
    }

    @Test
    void importFile_countersSkipsAuditAndRerunRules(CapturedOutput output) throws IOException {
        write("books.csv", BOOKS_CSV);

        BookImportService.ImportStatus first = runToEnd("books.csv", false);

        // лічильники
        assertThat(first.status()).isEqualTo("COMPLETED");
        assertThat(first.readCount()).isEqualTo(7);     // рядок 7 не прочитався (parse error) — це read skip
        assertThat(first.writeCount()).isEqualTo(3);    // 1 оновлена + 2 нові
        assertThat(first.filterCount()).isEqualTo(1);   // Clean Code без змін -> processor повернув null
        assertThat(first.skipCount()).isEqualTo(4);
        assertThat(first.readSkipCount()).isEqualTo(1);
        assertThat(first.processSkipCount()).isEqualTo(3);
        assertThat(first.launchedBy()).isEqualTo("admin");
        // chunk size з конфігурації (2): 7 прочитаних рядків -> щонайменше 4 коміти
        assertThat(explorer.getJobExecution(first.executionId()).getStepExecutions().iterator().next().getCommitCount())
                .isGreaterThanOrEqualTo(4);

        // кожен skip — з номером рядка і причиною
        assertThat(output).contains("skip line 5: title: must not be blank")
                .contains("skip line 6: publishedYear: 'abc' не є числом")
                .contains("skip line 7: cannot parse CSV")
                .contains("skip line 9:");

        // audit: зміни зробив імпорт, а не людина
        Book created = books.findFirstByIsbn("9781680502398").orElseThrow();
        assertThat(created.getCreatedBy()).isEqualTo(ImportIdentityListener.IMPORT_IDENTITY);
        Book updated = books.findFirstByIsbn("9780134685991").orElseThrow();
        assertThat(updated.getDescription()).isEqualTo("Updated description from the import");
        assertThat(updated.getCreatedBy()).isEqualTo("migration");
        assertThat(updated.getUpdatedBy()).isEqualTo(ImportIdentityListener.IMPORT_IDENTITY);
        assertThat(history.history(updated.getId()))
                .last().extracting(BookHistoryService.BookRevisionView::changedBy).isEqualTo(ImportIdentityListener.IMPORT_IDENTITY);
        assertThat(books.findFirstByIsbn("9780134757599").orElseThrow().getDescription())
                .isEqualTo("Improving the design, of existing code");

        // повтор того самого файлу -> відхилено; force=true -> свідомий повтор, нічого не змінено
        assertThatThrownBy(() -> imports.start("books.csv", false, "admin")).isInstanceOf(ImportAlreadyDoneException.class);
        BookImportService.ImportStatus forced = runToEnd("books.csv", true);
        assertThat(forced.executionId()).isNotEqualTo(first.executionId());
        assertThat(forced.writeCount()).isZero();
        assertThat(forced.filterCount()).isEqualTo(4);
    }

    @Test
    void tooManyInvalidRows_skipLimitExceeded_jobFails() throws IOException {
        String bad = IntStream.rangeClosed(1, 12).mapToObj(i -> ",no title " + i + ",,,").collect(Collectors.joining("\n"));
        write("bad.csv", "title,author,isbn,publishedYear,description\n" + bad + "\n");

        BookImportService.ImportStatus status = runToEnd("bad.csv", false);

        assertThat(status.status()).isEqualTo("FAILED");
    }

    @Test
    void pathTraversal_andUnknownFile_areRejected() throws IOException {
        Files.writeString(IMPORT_DIR.getParent().resolve("secret.csv"), "title,author,isbn,publishedYear,description\n");

        for (String name : List.of("../secret.csv", "..\\secret.csv", "/etc/passwd", "sub/books.csv", "books.txt", "", ".hidden.csv")) {
            assertThatThrownBy(() -> imports.start(name, false, "admin"))
                    .as(name).isInstanceOf(InvalidImportFileException.class);
        }
        assertThatThrownBy(() -> imports.start("missing.csv", false, "admin")).isInstanceOf(ImportFileNotFoundException.class);
    }

    @Test
    void restApi_202WithExecutionId_statusEndpoint_409_400() throws Exception {
        write("rest.csv", "title,author,isbn,publishedYear,description\nWorking Effectively with Legacy Code,Michael Feathers,,2004,\n");
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new BookImportController(imports))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        String body = mvc.perform(post("/api/admin/imports/books").param("file", "rest.csv"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/admin/imports/")))
                .andExpect(jsonPath("$.executionId").isNumber())
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"executionId\":(\\d+).*", "$1"));
        await().atMost(Duration.ofSeconds(20)).until(() -> imports.status(id).status().equals("COMPLETED"));

        mvc.perform(get("/api/admin/imports/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readCount").value(1))
                .andExpect(jsonPath("$.writeCount").value(1))
                .andExpect(jsonPath("$.filterCount").value(0))
                .andExpect(jsonPath("$.skipCount").value(0));
        mvc.perform(post("/api/admin/imports/books").param("file", "rest.csv")).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/imports/books").param("file", "../rest.csv")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/imports/999999")).andExpect(status().isNotFound());
    }
}
