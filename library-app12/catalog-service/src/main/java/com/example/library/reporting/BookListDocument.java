package com.example.library.reporting;

import java.util.List;

/** ЛР12 — дані для адміністративного PDF-звіту «Каталог книг». */
public record BookListDocument(String title, String generatedAt, String generatedBy, long totalRows, List<Row> rows) {

    public record Row(int no, Long id, String title, String author, String isbn, String publishedYear,
                      String createdBy, String updatedAt) {
    }
}
