package com.example.library.bookinfo;

/** ЛР9 — рейтинг книги (власний тип catalog-service, не залежить ні від JSON, ні від protobuf). */
public record BookRating(String isbn, double average, int votes) {
}
