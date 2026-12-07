package com.example.library.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ЛР11 — історія змін книги. Лише для ADMIN: шлях /api/admin/** закритий роллю ADMIN у SecurityConfig.
 */
@RestController
@RequiredArgsConstructor
public class BookHistoryController {

    private final BookHistoryService history;

    @GetMapping("/api/admin/books/{id}/history")
    public List<BookHistoryService.BookRevisionView> history(@PathVariable Long id) {
        return history.history(id);
    }
}
