package com.example.bookinfo;

import com.example.bookinfo.grpc.GrpcServerLifecycle;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сервіс стартує як окремий Spring Boot застосунок і відповідає по HTTP.
 * Налаштування за замовчуванням: gRPC-сервер ВИМКНЕНИЙ (біна GrpcServerLifecycle немає).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "book-info.latency-ms=0")
class BookInfoServiceApplicationTest {

    @Autowired private TestRestTemplate rest;
    @Autowired private ApplicationContext context;
    @LocalServerPort private int port;

    @Test
    void contextStarts_andServesRatingOverRest() {
        String body = rest.getForObject("http://localhost:" + port + "/api/book-info/9780132350884/rating", String.class);

        assertThat(body).contains("\"votes\":1520");
    }

    @Test
    void grpcServer_isDisabledByDefault() {
        assertThat(context.getBeanNamesForType(GrpcServerLifecycle.class)).isEmpty();
    }
}
