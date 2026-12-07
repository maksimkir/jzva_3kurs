package com.example.library.bookinfo.adapter;

import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookInfoUnavailableException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.BookRating;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ЛР9 — HTTP-адаптер проти СПРАВЖНЬОГО локального HTTP-сервера (JDK HttpServer), тому видно і справжні тайм-аути.
 * Перевіряємо: відповіді -> власні типи; 404 -> BookInfoNotFoundException; 5xx / інший статус / тайм-аут /
 * відмова з'єднання -> BookInfoUnavailableException (RestClientException назовні не виходить).
 */
class HttpBookInfoAdapterTest {

    private HttpServer server;
    private volatile int status;
    private volatile String body;
    private volatile long delayMs;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/api/book-info", exchange -> {
            sleep(delayMs);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            } catch (IOException ignored) {
                // клієнт уже відключився по тайм-ауту
            }
        });
        server.start();
        status = 200;
        delayMs = 0;
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private HttpBookInfoAdapter adapter(String baseUrl, Duration readTimeout) {
        BookInfoClientProperties.Http http = new BookInfoClientProperties.Http(baseUrl, Duration.ofMillis(300), readTimeout);
        return new HttpBookInfoAdapter(BookInfoHttpClientFactory.create(RestClient.builder(), http));
    }

    private HttpBookInfoAdapter adapter() {
        return adapter("http://localhost:" + server.getAddress().getPort(), Duration.ofMillis(500));
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void ok_responsesMappedToOwnTypes() {
        body = "{\"isbn\":\"9780132350884\",\"average\":4.7,\"votes\":1520}";
        BookRating rating = adapter().findRating("9780132350884");
        assertThat(rating).isEqualTo(new BookRating("9780132350884", 4.7, 1520));

        body = "{\"isbn\":\"9780132350884\",\"amount\":899.00,\"currency\":\"UAH\"}";
        BookPrice price = adapter().findPrice("9780132350884");
        assertThat(price.amount()).isEqualByComparingTo(new BigDecimal("899.00"));

        body = "{\"isbn\":\"9780132350884\",\"partnerLibraries\":3,\"copies\":7}";
        assertThat(adapter().findAvailability("9780132350884").copies()).isEqualTo(7);
    }

    @Test
    void status404_becomesNotFound() {
        status = 404;
        body = "{\"status\":404,\"detail\":\"not found\"}";

        assertThatThrownBy(() -> adapter().findRating("0000000000"))
                .isInstanceOf(BookInfoNotFoundException.class)
                .hasMessageContaining("0000000000");
    }

    @Test
    void status5xxOrOtherStatus_becomesUnavailable() {
        body = "{}";
        status = 500;
        assertThatThrownBy(() -> adapter().findPrice("1")).isInstanceOf(BookInfoUnavailableException.class);
        status = 503;
        assertThatThrownBy(() -> adapter().findPrice("1")).isInstanceOf(BookInfoUnavailableException.class);
        status = 400;
        assertThatThrownBy(() -> adapter().findPrice("1")).isInstanceOf(BookInfoUnavailableException.class);
    }

    @Test
    void slowService_readTimeout_becomesUnavailableWithoutHanging() {
        body = "{\"isbn\":\"1\",\"average\":4.0,\"votes\":1}";
        delayMs = 3000;

        long started = System.nanoTime();
        assertThatThrownBy(() -> adapter("http://localhost:" + server.getAddress().getPort(), Duration.ofMillis(300))
                .findRating("1"))
                .isInstanceOf(BookInfoUnavailableException.class);
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;

        assertThat(elapsedMs).as("чекали лише read-timeout, а не 3 с").isLessThan(2000);
    }

    @Test
    void connectionRefused_becomesUnavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        assertThatThrownBy(() -> adapter("http://localhost:" + closedPort, Duration.ofMillis(300)).findRating("1"))
                .isInstanceOf(BookInfoUnavailableException.class)
                .hasMessageContaining("HTTP");
    }
}
