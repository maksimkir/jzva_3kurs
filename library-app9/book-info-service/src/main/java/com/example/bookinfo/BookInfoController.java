package com.example.bookinfo;

import com.example.bookinfo.contract.AvailabilityResponse;
import com.example.bookinfo.contract.PriceResponse;
import com.example.bookinfo.contract.RatingResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ЛР9 — спосіб доступу №1: REST. Відповіді — DTO з модуля book-info-contract.
 * Без автентифікації (імітація публічного стороннього API).
 */
@RestController
@RequestMapping("/api/book-info/{isbn}")
@RequiredArgsConstructor
public class BookInfoController {

    private final BookInfoService service;

    @GetMapping("/rating")
    public RatingResponse rating(@PathVariable String isbn) {
        return service.rating(isbn);
    }

    @GetMapping("/availability")
    public AvailabilityResponse availability(@PathVariable String isbn) {
        return service.availability(isbn);
    }

    @GetMapping("/price")
    public PriceResponse price(@PathVariable String isbn) {
        return service.price(isbn);
    }

    /** Книги немає -> 404 з поясненням. */
    @ExceptionHandler(BookInfoNotFoundException.class)
    public ProblemDetail notFound(BookInfoNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }
}
