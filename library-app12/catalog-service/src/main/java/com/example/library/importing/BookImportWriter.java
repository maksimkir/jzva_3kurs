package com.example.library.importing;

import com.example.library.entity.Book;
import com.example.library.repository.BookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

/** ЛР11 — writer: зберігає chunk нових і оновлених книг однією транзакцією chunk-а. */
@Component
@RequiredArgsConstructor
public class BookImportWriter implements ItemWriter<Book> {

    private final BookRepository books;

    @Override
    public void write(Chunk<? extends Book> chunk) {
        books.saveAll(chunk.getItems());
    }
}
