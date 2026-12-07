package com.example.library.bookinfo.adapter;

import com.example.bookinfo.grpc.AvailabilityReply;
import com.example.bookinfo.grpc.BookInfoGrpc;
import com.example.bookinfo.grpc.IsbnRequest;
import com.example.bookinfo.grpc.PriceReply;
import com.example.bookinfo.grpc.RatingReply;
import com.example.library.bookinfo.BookAvailability;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookInfoUnavailableException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.BookRating;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.springframework.beans.factory.DisposableBean;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * ЛР9 — адаптер №2 для тих самих трьох портів: gRPC-клієнт (стаб BookInfoGrpc згенеровано з book_info.proto).
 * Обирається при {@code library.book-info.transport: grpc} (див. BookInfoAdapterConfig).
 * <ul>
 *   <li>канал — з конфігурації ({@code library.book-info.grpc.target}); закривається разом із застосунком;</li>
 *   <li>КОЖЕН виклик має deadline ({@code library.book-info.grpc.deadline});</li>
 *   <li>NOT_FOUND -> {@link BookInfoNotFoundException}; будь-який інший статус (UNAVAILABLE, DEADLINE_EXCEEDED, ...)
 *       -> {@link BookInfoUnavailableException}. StatusRuntimeException назовні не виходить.</li>
 * </ul>
 */
public class GrpcBookInfoAdapter implements BookInfoAdapter, DisposableBean {

    private final ManagedChannel channel;
    private final Duration deadline;

    public GrpcBookInfoAdapter(BookInfoClientProperties properties) {
        this(ManagedChannelBuilder.forTarget(properties.grpc().target()).usePlaintext().build(),
                properties.grpc().deadline());
    }

    GrpcBookInfoAdapter(ManagedChannel channel, Duration deadline) {
        this.channel = channel;
        this.deadline = deadline;
    }

    @Override
    public BookRating findRating(String isbn) {
        RatingReply r = call(isbn, stub -> stub.getRating(request(isbn)));
        return new BookRating(r.getIsbn(), r.getAverage(), r.getVotes());
    }

    @Override
    public BookAvailability findAvailability(String isbn) {
        AvailabilityReply a = call(isbn, stub -> stub.getAvailability(request(isbn)));
        return new BookAvailability(a.getIsbn(), a.getPartnerLibraries(), a.getCopies());
    }

    @Override
    public BookPrice findPrice(String isbn) {
        PriceReply p = call(isbn, stub -> stub.getPrice(request(isbn)));
        return new BookPrice(p.getIsbn(), BigDecimal.valueOf(p.getAmountMinor(), 2), p.getCurrency());
    }

    private static IsbnRequest request(String isbn) {
        return IsbnRequest.newBuilder().setIsbn(isbn).build();
    }

    private <T> T call(String isbn, Function<BookInfoGrpc.BookInfoBlockingStub, T> rpc) {
        BookInfoGrpc.BookInfoBlockingStub stub = BookInfoGrpc.newBlockingStub(channel)
                .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS); // deadline на кожен виклик
        try {
            return rpc.apply(stub);
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                throw BookInfoNotFoundException.forIsbn(isbn);
            }
            throw new BookInfoUnavailableException("book-info-service недоступний (gRPC " + e.getStatus().getCode() + ")", e);
        }
    }

    @Override
    public void destroy() throws InterruptedException {
        channel.shutdown();
        if (!channel.awaitTermination(5, TimeUnit.SECONDS)) {
            channel.shutdownNow();
        }
    }
}
