package com.example.bookinfo.contract;

/** ЛР9 — REST: {@code GET /api/book-info/{isbn}/availability}. */
public record AvailabilityResponse(String isbn, int partnerLibraries, int copies) {
}
