package com.example.bookinfo;

import org.springframework.boot.SpringApplication;
import com.example.bookinfo.grpc.GrpcServerProperties;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** ЛР7: власний main-клас book-info-service (порт 8082). ЛР9: + gRPC-сервер (порт 9092, якщо увімкнений). */
@SpringBootApplication
@EnableConfigurationProperties(GrpcServerProperties.class)
public class BookInfoServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(BookInfoServiceApplication.class, args);
    }
}
