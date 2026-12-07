package com.example.bookinfo.grpc;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ЛР9 — справжній gRPC-сервер у застосунку (увімкнений властивістю, порт 0 = будь-який вільний):
 * відповідає на rpc, для невідомого ISBN повертає NOT_FOUND, зупиняється разом із застосунком.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "book-info.latency-ms=0",
        "book-info.grpc.enabled=true",
        "book-info.grpc.port=0"
})
class GrpcServerTest {

    @Autowired private GrpcServerLifecycle server;
    @Autowired private ConfigurableApplicationContext context;

    private ManagedChannel channel;
    private BookInfoGrpc.BookInfoBlockingStub stub;

    @BeforeEach
    void connect() {
        channel = ManagedChannelBuilder.forAddress("localhost", server.getPort()).usePlaintext().build();
        stub = BookInfoGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void close() {
        channel.shutdownNow();
    }

    private static IsbnRequest isbn(String value) {
        return IsbnRequest.newBuilder().setIsbn(value).build();
    }

    @Test
    void serverStartedWithApplication_andAnswersAllThreeRpcs() {
        assertThat(server.isRunning()).isTrue();

        assertThat(stub.getRating(isbn("9780132350884")).getVotes()).isEqualTo(1520);
        assertThat(stub.getAvailability(isbn("9780132350884")).getPartnerLibraries()).isEqualTo(3);
        PriceReply price = stub.getPrice(isbn("9780132350884"));
        assertThat(price.getAmountMinor()).isEqualTo(89900);
        assertThat(price.getCurrency()).isEqualTo("UAH");
    }

    @Test
    void unknownIsbn_returnsNotFoundStatus() {
        assertThatThrownBy(() -> stub.getPrice(isbn("0000000000")))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
                    assertThat(e.getStatus().getDescription()).contains("0000000000");
                });
    }

    @Test
    void lifecycle_isManagedBySpring() {
        assertThat(context.getBean(GrpcServerLifecycle.class).isAutoStartup()).isTrue();
    }
}
