package com.example.library.importing;

import com.example.library.audit.CurrentAuditor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * ЛР11 — запуск імпорту і його стан (лише ADMIN: /api/admin/**).
 * <ul>
 *   <li>{@code POST /api/admin/imports/books?file=books.csv[&force=true]} -> 202 Accepted + id виконання (job іде у фоні);</li>
 *   <li>{@code GET /api/admin/imports/{executionId}} -> статус і лічильники read / write / filter / skip.</li>
 * </ul>
 */
@RestController
@RequiredArgsConstructor
public class BookImportController {

    private final BookImportService imports;

    @PostMapping("/api/admin/imports/books")
    public ResponseEntity<BookImportService.ImportStatus> start(@RequestParam String file,
                                                                @RequestParam(defaultValue = "false") boolean force) {
        BookImportService.ImportStatus status = imports.start(file, force, CurrentAuditor.resolve());
        return ResponseEntity.accepted()
                .location(URI.create("/api/admin/imports/" + status.executionId()))
                .body(status);
    }

    @GetMapping("/api/admin/imports/{executionId}")
    public BookImportService.ImportStatus status(@PathVariable Long executionId) {
        return imports.status(executionId);
    }
}
