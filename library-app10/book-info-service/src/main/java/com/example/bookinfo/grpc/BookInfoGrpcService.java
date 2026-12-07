package com.example.bookinfo.grpc;

import com.example.bookinfo.BookInfoCatalog;
import com.example.bookinfo.BookInfoNotFoundException;
import com.example.bookinfo.BookInfoService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.function.Function;

/**
 * ЛР9 — спосіб доступу №2: gRPC. Реалізує сервіс {@code BookInfo} з book_info.proto
 * (базовий клас BookInfoGrpc.BookInfoImplBase згенеровано під час збірки модуля book-info-contract).
 * <p>
 * Книги немає -> статус {@code NOT_FOUND}; будь-яка інша помилка -> {@code INTERNAL}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookInfoGrpcService extends BookInfoGrpc.BookInfoImplBase {

    private final BookInfoService service;

    @Override
    public void getRating(IsbnRequest request, StreamObserver<RatingReply> responseObserver) {
        reply(request, responseObserver, isbn -> {
            BookInfoCatalog.Entry e = service.entry(isbn);
            return RatingReply.newBuilder().setIsbn(e.isbn()).setAverage(e.average()).setVotes(e.votes()).build();
        });
    }

    @Override
    public void getAvailability(IsbnRequest request, StreamObserver<AvailabilityReply> responseObserver) {
        reply(request, responseObserver, isbn -> {
            BookInfoCatalog.Entry e = service.entry(isbn);
            return AvailabilityReply.newBuilder().setIsbn(e.isbn())
                    .setPartnerLibraries(e.partnerLibraries()).setCopies(e.copies()).build();
        });
    }

    @Override
    public void getPrice(IsbnRequest request, StreamObserver<PriceReply> responseObserver) {
        reply(request, responseObserver, isbn -> {
            BookInfoCatalog.Entry e = service.entry(isbn);
            return PriceReply.newBuilder().setIsbn(e.isbn()).setAmountMinor(e.priceMinor()).setCurrency(e.currency()).build();
        });
    }

    /** Унарний виклик: або одна відповідь + onCompleted, або onError зі статусом gRPC. */
    private static <T> void reply(IsbnRequest request, StreamObserver<T> observer, Function<String, T> action) {
        try {
            observer.onNext(action.apply(request.getIsbn()));
            observer.onCompleted();
        } catch (BookInfoNotFoundException e) {
            observer.onError(Status.NOT_FOUND.withDescription(e.getMessage()).asRuntimeException());
        } catch (RuntimeException e) {
            log.error("[grpc] {} failed", request.getIsbn(), e);
            observer.onError(Status.INTERNAL.withDescription("book-info-service error").asRuntimeException());
        }
    }
}
