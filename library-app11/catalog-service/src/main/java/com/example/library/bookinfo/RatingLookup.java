package com.example.library.bookinfo;

/**
 * ЛР9 — порт №1: рейтинг книги (дані належать book-info-service).
 * Контролери й сервіси знають лише цей інтерфейс; як саме виконується виклик (HTTP чи gRPC) — справа адаптера.
 *
 * @throws BookInfoNotFoundException    книги з таким ISBN у book-info-service немає
 * @throws BookInfoUnavailableException сервіс недоступний / тайм-аут / deadline / інша помилка
 */
public interface RatingLookup {

    BookRating findRating(String isbn);
}
