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
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.Deadline;
import io.grpc.ManagedChannel;
import io.grpc.MethodDescriptor;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ЛР9 — gRPC-адаптер проти gRPC-сервера в пам'яті (in-process) з тим самим контрактом book_info.proto.
 * Перевіряємо: відповіді -> власні типи; NOT_FOUND -> BookInfoNotFoundException; інші статуси, deadline,
 * відмова з'єднання -> BookInfoUnavailableException; у КОЖНОГО виклику є deadline.
 */
class GrpcBookInfoAdapterTest {

    /** Фейковий book-info-service: поведінку задає тест. */
    static class FakeBookInfo extends BookInfoGrpc.BookInfoImplBase {
        volatile Status failure;
        volatile long delayMs;

        private boolean fail(StreamObserver<?> observer) {
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (failure != null) {
                observer.onError(failure.asRuntimeException());
                return true;
            }
            return false;
        }

        @Override
        public void getRating(IsbnRequest request, StreamObserver<RatingReply> observer) {
            if (!fail(observer)) {
                observer.onNext(RatingReply.newBuilder().setIsbn(request.getIsbn()).setAverage(4.7).setVotes(1520).build());
                observer.onCompleted();
            }
        }

        @Override
        public void getAvailability(IsbnRequest request, StreamObserver<AvailabilityReply> observer) {
            if (!fail(observer)) {
                observer.onNext(AvailabilityReply.newBuilder().setIsbn(request.getIsbn()).setPartnerLibraries(3).setCopies(7).build());
                observer.onCompleted();
            }
        }

        @Override
        public void getPrice(IsbnRequest request, StreamObserver<PriceReply> observer) {
            if (!fail(observer)) {
                observer.onNext(PriceReply.newBuilder().setIsbn(request.getIsbn()).setAmountMinor(89900).setCurrency("UAH").build());
                observer.onCompleted();
            }
        }
    }

    private final FakeBookInfo service = new FakeBookInfo();
    private final List<Deadline> deadlines = new CopyOnWriteArrayList<>();
    private Server server;
    private ManagedChannel channel;
    private GrpcBookInfoAdapter adapter;

    @BeforeEach
    void start() throws IOException {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).addService(service).build().start();
        ClientInterceptor recordDeadline = new ClientInterceptor() {
            @Override
            public <Q, R> ClientCall<Q, R> interceptCall(MethodDescriptor<Q, R> method, CallOptions options, Channel next) {
                deadlines.add(options.getDeadline());
                return next.newCall(method, options);
            }
        };
        channel = InProcessChannelBuilder.forName(name).intercept(recordDeadline).build();
        adapter = new GrpcBookInfoAdapter(channel, Duration.ofMillis(300));
    }

    @AfterEach
    void stop() throws InterruptedException {
        adapter.destroy();
        server.shutdownNow();
    }

    @Test
    void ok_repliesMappedToOwnTypes_andEveryCallHasDeadline() {
        assertThat(adapter.findRating("9780132350884")).isEqualTo(new BookRating("9780132350884", 4.7, 1520));
        assertThat(adapter.findAvailability("9780132350884")).isEqualTo(new BookAvailability("9780132350884", 3, 7));
        BookPrice price = adapter.findPrice("9780132350884");
        assertThat(price.amount()).isEqualByComparingTo(new BigDecimal("899.00"));
        assertThat(price.currency()).isEqualTo("UAH");

        assertThat(deadlines).hasSize(3).allSatisfy(d -> assertThat(d).isNotNull());
    }

    @Test
    void notFoundStatus_becomesNotFound() {
        service.failure = Status.NOT_FOUND.withDescription("no such book");

        assertThatThrownBy(() -> adapter.findPrice("0000000000"))
                .isInstanceOf(BookInfoNotFoundException.class)
                .hasMessageContaining("0000000000");
    }

    @Test
    void otherStatuses_becomeUnavailable() {
        service.failure = Status.UNAVAILABLE;
        assertThatThrownBy(() -> adapter.findRating("1")).isInstanceOf(BookInfoUnavailableException.class);
        service.failure = Status.INTERNAL;
        assertThatThrownBy(() -> adapter.findRating("1")).isInstanceOf(BookInfoUnavailableException.class)
                .hasMessageContaining("INTERNAL");
    }

    @Test
    void slowServer_deadlineExceeded_becomesUnavailableWithoutHanging() {
        service.delayMs = 3000;

        long started = System.nanoTime();
        assertThatThrownBy(() -> adapter.findAvailability("1"))
                .isInstanceOf(BookInfoUnavailableException.class)
                .hasMessageContaining("DEADLINE_EXCEEDED");
        assertThat((System.nanoTime() - started) / 1_000_000).as("чекали лише deadline").isLessThan(2000);
    }

    @Test
    void noServer_connectionRefused_becomesUnavailable() throws InterruptedException {
        BookInfoClientProperties props = new BookInfoClientProperties(BookInfoClientProperties.Transport.GRPC,
                new BookInfoClientProperties.Http("http://unused", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new BookInfoClientProperties.Grpc("localhost:1", Duration.ofMillis(500)));
        GrpcBookInfoAdapter real = new GrpcBookInfoAdapter(props);
        try {
            assertThatThrownBy(() -> real.findRating("1"))
                    .isInstanceOf(BookInfoUnavailableException.class)
                    .hasMessageContaining("gRPC");
        } finally {
            real.destroy();
        }
    }
}
