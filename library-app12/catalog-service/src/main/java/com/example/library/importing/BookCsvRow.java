package com.example.library.importing;

import lombok.Data;

/** ЛР11 — один рядок CSV (title,author,isbn,publishedYear,description) + його номер у файлі (для логів skip). */
@Data
public class BookCsvRow {
    private long lineNumber;
    private String title;
    private String author;
    private String isbn;
    private String publishedYear;
    private String description;
}
