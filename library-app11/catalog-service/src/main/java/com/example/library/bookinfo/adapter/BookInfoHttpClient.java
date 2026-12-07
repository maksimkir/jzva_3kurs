package com.example.library.bookinfo.adapter;

import com.example.bookinfo.contract.AvailabilityResponse;
import com.example.bookinfo.contract.PriceResponse;
import com.example.bookinfo.contract.RatingResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/**
 * ЛР9 — ДЕКЛАРАТИВНИЙ HTTP-клієнт (Spring HTTP Interface, @HttpExchange): лише інтерфейс з анотаціями,
 * реалізацію під час старту створює HttpServiceProxyFactory (див. HttpBookInfoClientConfig).
 * Відповіді — DTO з модуля book-info-contract.
 */
@HttpExchange("/api/book-info/{isbn}")
public interface BookInfoHttpClient {

    @GetExchange("/rating")
    RatingResponse rating(@PathVariable String isbn);

    @GetExchange("/availability")
    AvailabilityResponse availability(@PathVariable String isbn);

    @GetExchange("/price")
    PriceResponse price(@PathVariable String isbn);
}
