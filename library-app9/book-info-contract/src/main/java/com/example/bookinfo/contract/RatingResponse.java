package com.example.bookinfo.contract;

/** ЛР9 — REST: {@code GET /api/book-info/{isbn}/rating}. */
public record RatingResponse(String isbn, double average, int votes) {
}
