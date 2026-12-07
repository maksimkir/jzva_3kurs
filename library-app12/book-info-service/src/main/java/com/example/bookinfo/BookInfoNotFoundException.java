package com.example.bookinfo;

/** ЛР9 — книги з таким ISBN у book-info-service немає. REST -> 404, gRPC -> NOT_FOUND. */
public class BookInfoNotFoundException extends RuntimeException {

    public BookInfoNotFoundException(String isbn) {
        super("Книгу з ISBN " + isbn + " не знайдено в book-info-service");
    }
}
