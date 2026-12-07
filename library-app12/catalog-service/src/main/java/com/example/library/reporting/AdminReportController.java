package com.example.library.reporting;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * ЛР12 — адміністративні звіти (лише ADMIN: /api/admin/**).
 * <ul>
 *   <li>{@code GET /api/admin/reports/books.pdf} — список книг у PDF (нумерація сторінок, заголовок таблиці на кожній),
 *       не більше library.reporting.list-max-rows, інакше 422 з порадою взяти CSV;</li>
 *   <li>{@code GET /api/admin/reports/books.csv} — весь список потоково.</li>
 * </ul>
 */
@RestController
@RequiredArgsConstructor
public class AdminReportController {

    private final ReportService reports;
    private final BookCsvExporter csv;

    @GetMapping("/api/admin/reports/books.pdf")
    public ResponseEntity<byte[]> booksPdf() {
        byte[] pdf = reports.bookListPdf();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("books.pdf").build().toString())
                .body(pdf);
    }

    @GetMapping("/api/admin/reports/books.csv")
    public ResponseEntity<StreamingResponseBody> booksCsv() {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("books.csv").build().toString())
                .body(csv::export);
    }
}
