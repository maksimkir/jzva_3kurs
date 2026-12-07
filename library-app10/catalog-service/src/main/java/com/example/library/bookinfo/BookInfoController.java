package com.example.library.bookinfo;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ЛР9 — ендпоінти трьох бізнес-дій (потрібен JWT, як і для решти /api/**).
 * Помилки book-info-service приходять сюди вже як BookInfoNotFoundException / BookInfoUnavailableException,
 * а GlobalExceptionHandler робить з них 404 / 503.
 */
@RestController
@RequestMapping("/api/books/{id}")
@RequiredArgsConstructor
public class BookInfoController {

    private final BookInfoQueryService service;

    @GetMapping("/rating")
    public BookRating rating(@PathVariable Long id) {
        return service.rating(id);
    }

    @GetMapping("/availability")
    public BookAvailability availability(@PathVariable Long id) {
        return service.availability(id);
    }

    @GetMapping("/price")
    public BookPrice price(@PathVariable Long id) {
        return service.price(id);
    }
}
