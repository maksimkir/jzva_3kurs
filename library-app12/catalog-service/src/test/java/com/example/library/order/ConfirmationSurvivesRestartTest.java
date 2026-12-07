package com.example.library.order;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР12 — «перезапуск програми»: перший запуск застосунку генерує і зберігає підтвердження, застосунок ЗУПИНЯЄТЬСЯ,
 * другий запуск (новий Spring-контекст, та сама БД) віддає збережений документ — байт у байт, новий не генерується.
 */
class ConfirmationSurvivesRestartTest {

    private static final String DB = "jdbc:h2:mem:lab12restart;DB_CLOSE_DELAY=-1";

    private static ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(OrderItSupport.App.class).web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + DB, "--spring.datasource.username=sa", "--spring.datasource.password=",
                        "--spring.datasource.driver-class-name=org.h2.Driver");
    }

    @Test
    void storedConfirmationIsReturnedAfterRestart_notRegenerated() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("user", null, List.of()));
        try {
            Long orderId;
            StoredDocumentService.StoredDocument beforeRestart;
            try (ConfigurableApplicationContext app = startApplication()) {
                OrderService orders = app.getBean(OrderService.class);
                orderId = orders.create(new CreateOrderRequest(List.of(new CreateOrderRequest.Line(1L, 1)))).getId();
                beforeRestart = app.getBean(StoredDocumentService.class).confirmation(orders.get(orderId));
            }
            assertThat(beforeRestart.generatedNow()).isTrue();

            try (ConfigurableApplicationContext restarted = startApplication()) {
                StoredDocumentService.StoredDocument afterRestart = restarted.getBean(StoredDocumentService.class)
                        .confirmation(restarted.getBean(OrderService.class).get(orderId));

                assertThat(afterRestart.generatedNow()).isFalse();
                assertThat(afterRestart.sha256()).isEqualTo(beforeRestart.sha256());
                assertThat(afterRestart.content()).isEqualTo(beforeRestart.content());
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
