package com.example.library.bookinfo;

/**
 * ЛР9 — порт №3: ціна купівлі книги (дані належать book-info-service).
 *
 * @throws BookInfoNotFoundException    книги з таким ISBN немає
 * @throws BookInfoUnavailableException сервіс недоступний / тайм-аут / deadline / інша помилка
 */
public interface PriceLookup {

    BookPrice findPrice(String isbn);
}
