package com.example.bookinfo.grpc;

import io.grpc.Grpc;
import io.grpc.InsecureServerCredentials;
import io.grpc.Server;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.TimeUnit;

/**
 * ЛР9 — gRPC-сервер, що стартує і зупиняється РАЗОМ із застосунком (SmartLifecycle).
 * <ul>
 *   <li>бін існує лише при {@code book-info.grpc.enabled=true} — за замовчуванням сервер вимкнений;</li>
 *   <li>порт — з налаштувань ({@code book-info.grpc.port});</li>
 *   <li>при зупинці застосунку — shutdown і очікування завершення поточних викликів.</li>
 * </ul>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "book-info.grpc", name = "enabled", havingValue = "true")
public class GrpcServerLifecycle implements SmartLifecycle {

    private final Server server;
    private volatile boolean running;

    public GrpcServerLifecycle(GrpcServerProperties properties, BookInfoGrpcService service) {
        this.server = Grpc.newServerBuilderForPort(properties.port(), InsecureServerCredentials.create())
                .addService(service)
                .build();
    }

    @Override
    public void start() {
        try {
            server.start();
            running = true;
            log.info("[grpc] server started on port {}", server.getPort());
        } catch (IOException e) {
            throw new UncheckedIOException("gRPC server failed to start", e);
        }
    }

    @Override
    public void stop() {
        server.shutdown();
        try {
            if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                server.shutdownNow();
            }
        } catch (InterruptedException e) {
            server.shutdownNow();
            Thread.currentThread().interrupt();
        }
        running = false;
        log.info("[grpc] server stopped");
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Фактичний порт (корисно, коли в налаштуваннях 0). */
    public int getPort() {
        return server.getPort();
    }
}
