package com.example.library.bookinfo;

/**
 * ЛР9 — власний виняток «недоступно» для ОБОХ адаптерів: відмова з'єднання, тайм-аут, deadline,
 * будь-яка 5xx або інший статус, крім «не знайдено». GlobalExceptionHandler -> 503.
 * Решта коду ніколи не бачить RestClientException / StatusRuntimeException — лише цей тип.
 */
public class BookInfoUnavailableException extends RuntimeException {

    public BookInfoUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
