package com.example.library.bookinfo;

import com.example.library.dto.BookDto;
import com.example.library.service.BookService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * ЛР9 — три бізнес-дії catalog-service, яким потрібні дані book-info-service:
 * <ol>
 *   <li>рейтинг книги — {@link RatingLookup};</li>
 *   <li>наявність у бібліотеках-партнерах — {@link AvailabilityLookup};</li>
 *   <li>ціна купівлі — {@link PriceLookup}.</li>
 * </ol>
 * Сервіс працює лише з портами (інтерфейсами) — не знає, HTTP це чи gRPC.
 */
@Service
@RequiredArgsConstructor
public class BookInfoQueryService {

    private final BookService bookService;
    private final RatingLookup ratings;
    private final AvailabilityLookup availability;
    private final PriceLookup prices;

    public BookRating rating(Long bookId) {
        return ratings.findRating(isbnOf(bookId));
    }

    public BookAvailability availability(Long bookId) {
        return availability.findAvailability(isbnOf(bookId));
    }

    public BookPrice price(Long bookId) {
        return prices.findPrice(isbnOf(bookId));
    }

    /** Книга з нашої БД (немає -> 404 ResourceNotFoundException); дані в book-info-service шукаються за ISBN. */
    private String isbnOf(Long bookId) {
        BookDto book = bookService.findById(bookId);
        if (book.getIsbn() == null || book.getIsbn().isBlank()) {
            throw BookInfoNotFoundException.noIsbn(bookId);
        }
        return book.getIsbn();
    }
}
