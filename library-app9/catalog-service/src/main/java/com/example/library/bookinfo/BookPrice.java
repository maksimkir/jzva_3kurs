package com.example.library.bookinfo;

import java.math.BigDecimal;

/** ЛР9 — ціна книги. */
public record BookPrice(String isbn, BigDecimal amount, String currency) {
}
