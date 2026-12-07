package com.example.bookinfo.contract;

import java.math.BigDecimal;

/** ЛР9 — REST: {@code GET /api/book-info/{isbn}/price}. */
public record PriceResponse(String isbn, BigDecimal amount, String currency) {
}
