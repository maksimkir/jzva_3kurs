package com.example.library.bookinfo.adapter;

import com.example.bookinfo.contract.AvailabilityResponse;
import com.example.bookinfo.contract.PriceResponse;
import com.example.bookinfo.contract.RatingResponse;
import com.example.library.bookinfo.BookAvailability;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookInfoUnavailableException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.BookRating;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.function.Supplier;

/**
 * ЛР9 — адаптер №1 для трьох портів: REST через декларативний {@link BookInfoHttpClient}.
 * Обирається при {@code library.book-info.transport: http} (див. BookInfoAdapterConfig).
 * <p>
 * Перетворення помилок (назовні не виходить жоден RestClientException):
 * 404 -> {@link BookInfoNotFoundException}; відмова з'єднання, тайм-аут, 5xx, будь-який інший статус ->
 * {@link BookInfoUnavailableException}.
 */
public class HttpBookInfoAdapter implements BookInfoAdapter {

    private final BookInfoHttpClient client;

    public HttpBookInfoAdapter(BookInfoHttpClient client) {
        this.client = client;
    }

    @Override
    public BookRating findRating(String isbn) {
        RatingResponse r = call(isbn, () -> client.rating(isbn));
        return new BookRating(r.isbn(), r.average(), r.votes());
    }

    @Override
    public BookAvailability findAvailability(String isbn) {
        AvailabilityResponse a = call(isbn, () -> client.availability(isbn));
        return new BookAvailability(a.isbn(), a.partnerLibraries(), a.copies());
    }

    @Override
    public BookPrice findPrice(String isbn) {
        PriceResponse p = call(isbn, () -> client.price(isbn));
        return new BookPrice(p.isbn(), p.amount(), p.currency());
    }

    private static <T> T call(String isbn, Supplier<T> request) {
        try {
            return request.get();
        } catch (HttpClientErrorException.NotFound e) {
            throw BookInfoNotFoundException.forIsbn(isbn);
        } catch (RestClientException e) { // ResourceAccessException (з'єднання/тайм-аут), 5xx, інші 4xx
            throw new BookInfoUnavailableException("book-info-service недоступний (HTTP): " + e.getMessage(), e);
        }
    }
}
