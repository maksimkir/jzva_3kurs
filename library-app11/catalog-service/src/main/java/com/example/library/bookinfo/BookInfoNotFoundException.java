package com.example.library.bookinfo;

/**
 * ЛР9 — власний виняток «не знайдено» для ОБОХ адаптерів:
 * HTTP 404 від book-info-service або gRPC-статус NOT_FOUND. GlobalExceptionHandler -> 404.
 */
public class BookInfoNotFoundException extends RuntimeException {

    public BookInfoNotFoundException(String message) {
        super(message);
    }

    public static BookInfoNotFoundException forIsbn(String isbn) {
        return new BookInfoNotFoundException("Книгу з ISBN " + isbn + " не знайдено в book-info-service");
    }

    public static BookInfoNotFoundException noIsbn(Long bookId) {
        return new BookInfoNotFoundException("У книги " + bookId + " немає ISBN, а book-info-service шукає книги за ISBN");
    }
}
