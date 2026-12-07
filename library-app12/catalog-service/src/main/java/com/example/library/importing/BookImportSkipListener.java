package com.example.library.importing;

import com.example.library.entity.Book;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.stereotype.Component;

/** ЛР11 — КОЖЕН пропущений рядок логується з номером рядка і причиною. */
@Slf4j
@Component
public class BookImportSkipListener implements SkipListener<BookCsvRow, Book> {

    @Override
    public void onSkipInRead(Throwable t) {
        if (t instanceof FlatFileParseException e) {
            log.warn("[import] skip line {}: cannot parse CSV ({}) — '{}'", e.getLineNumber(), rootMessage(e), e.getInput());
        } else {
            log.warn("[import] skip while reading: {}", t.toString());
        }
    }

    @Override
    public void onSkipInProcess(BookCsvRow row, Throwable t) {
        log.warn("[import] skip line {}: {}", row.getLineNumber(), t.getMessage());
    }

    @Override
    public void onSkipInWrite(Book book, Throwable t) {
        log.warn("[import] skip book '{}' while writing: {}", book.getTitle(), t.toString());
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage();
    }
}
