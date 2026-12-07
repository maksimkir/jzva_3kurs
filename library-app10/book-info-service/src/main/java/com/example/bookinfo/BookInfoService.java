package com.example.bookinfo;

import com.example.bookinfo.contract.AvailabilityResponse;
import com.example.bookinfo.contract.PriceResponse;
import com.example.bookinfo.contract.RatingResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * ЛР9 — логіка сервісу B, спільна для обох способів доступу: REST ({@link BookInfoController})
 * і gRPC ({@code grpc.BookInfoGrpcService}). Обидва повертають ті самі дані й ту саму помилку «не знайдено».
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookInfoService {

    private final BookInfoCatalog catalog;
    private final LatencySimulator latency;

    public RatingResponse rating(String isbn) {
        BookInfoCatalog.Entry e = find(isbn);
        log.info("[book-info] rating for isbn {} -> {} ({} votes)", isbn, e.average(), e.votes());
        return new RatingResponse(e.isbn(), e.average(), e.votes());
    }

    public AvailabilityResponse availability(String isbn) {
        BookInfoCatalog.Entry e = find(isbn);
        log.info("[book-info] availability for isbn {} -> {} libraries, {} copies", isbn, e.partnerLibraries(), e.copies());
        return new AvailabilityResponse(e.isbn(), e.partnerLibraries(), e.copies());
    }

    public PriceResponse price(String isbn) {
        BookInfoCatalog.Entry e = find(isbn);
        log.info("[book-info] price for isbn {} -> {} {}", isbn, e.priceMinor(), e.currency());
        return new PriceResponse(e.isbn(), BigDecimal.valueOf(e.priceMinor(), 2), e.currency());
    }

    /** Ціна в копійках — для gRPC (int64 amount_minor). */
    public BookInfoCatalog.Entry entry(String isbn) {
        return find(isbn);
    }

    private BookInfoCatalog.Entry find(String isbn) {
        latency.simulate(); // імітація повільного сервісу — для перевірки тайм-аутів / deadline у catalog-service
        return catalog.find(isbn).orElseThrow(() -> new BookInfoNotFoundException(isbn));
    }
}
