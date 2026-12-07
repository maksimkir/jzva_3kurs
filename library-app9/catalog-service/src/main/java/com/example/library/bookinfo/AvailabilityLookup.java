package com.example.library.bookinfo;

/**
 * ЛР9 — порт №2: наявність книги в бібліотеках-партнерах (дані належать book-info-service).
 *
 * @throws BookInfoNotFoundException    книги з таким ISBN немає
 * @throws BookInfoUnavailableException сервіс недоступний / тайм-аут / deadline / інша помилка
 */
public interface AvailabilityLookup {

    BookAvailability findAvailability(String isbn);
}
