package com.example.library.bookinfo.adapter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * ЛР9 — ВИБІР АДАПТЕРА властивістю {@code library.book-info.transport}.
 * <ul>
 *   <li>{@code http} -> {@link HttpBookInfoAdapter} (декларативний клієнт {@link BookInfoHttpClient});</li>
 *   <li>{@code grpc} -> {@link GrpcBookInfoAdapter};</li>
 *   <li>будь-яке інше значення не перетворюється на enum {@code Transport} — застосунок НЕ СТАРТУЄ з повідомленням
 *       «Failed to bind properties under 'library.book-info.transport'». Адаптер ніколи не обирається «мовчки».</li>
 * </ul>
 * Один бін реалізує всі три порти — RatingLookup, AvailabilityLookup, PriceLookup.
 * <p>
 * ЛР10: цей бін — «сирий» транспорт. Застосунок отримує порти через декоратор
 * {@code bookinfo.resilience.ResilientBookInfoAdapter} (@Primary), який огортає цей бін (ім'я {@link #TRANSPORT_BEAN}).
 */
@Slf4j
@Configuration
public class BookInfoAdapterConfig {

    public static final String TRANSPORT_BEAN = "bookInfoTransportAdapter";

    @Bean(TRANSPORT_BEAN)
    BookInfoAdapter bookInfoTransportAdapter(BookInfoClientProperties properties, RestClient.Builder restClientBuilder) {
        BookInfoAdapter adapter = switch (properties.transport()) {
            case HTTP -> new HttpBookInfoAdapter(BookInfoHttpClientFactory.create(restClientBuilder, properties.http()));
            case GRPC -> new GrpcBookInfoAdapter(properties);
        };
        log.info("[book-info] transport={} -> {}", properties.transport(), adapter.getClass().getSimpleName());
        return adapter;
    }
}
