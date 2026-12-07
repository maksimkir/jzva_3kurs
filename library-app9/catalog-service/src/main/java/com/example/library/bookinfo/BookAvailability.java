package com.example.library.bookinfo;

/** ЛР9 — наявність книги в бібліотеках-партнерах. */
public record BookAvailability(String isbn, int partnerLibraries, int copies) {
}
