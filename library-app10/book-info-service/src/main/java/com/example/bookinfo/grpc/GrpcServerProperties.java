package com.example.bookinfo.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ЛР9 — налаштування gRPC-сервера (application.yml, префікс {@code book-info.grpc}).
 *
 * @param enabled за замовчуванням false — сервер вмикається лише явно (BOOK_INFO_GRPC_ENABLED=true)
 * @param port    порт gRPC (0 — будь-який вільний, для тестів)
 */
@ConfigurationProperties(prefix = "book-info.grpc")
public record GrpcServerProperties(boolean enabled, int port) {
}
