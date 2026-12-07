package com.example.library.bookinfo.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.core.registry.EntryAddedEvent;
import io.github.resilience4j.core.registry.EntryRemovedEvent;
import io.github.resilience4j.core.registry.EntryReplacedEvent;
import io.github.resilience4j.core.registry.RegistryEventConsumer;
import io.github.resilience4j.retry.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ЛР10 — журнал ходу виконання: окремий запис для КОЖНОЇ повторної спроби і для КОЖНОЇ зміни стану вимикача.
 * Resilience4j передає ці слухачі в реєстри при створенні кожного Retry / CircuitBreaker.
 */
@Slf4j
@Configuration
public class ResilienceEventLogging {

    @Bean
    RegistryEventConsumer<Retry> retryEventLogger() {
        return new RegistryEventConsumer<>() {
            @Override
            public void onEntryAddedEvent(EntryAddedEvent<Retry> event) {
                Retry retry = event.getAddedEntry();
                retry.getEventPublisher()
                        .onRetry(e -> log.warn("[resilience] retry '{}': attempt #{} failed ({}), next try in {} ms",
                                e.getName(), e.getNumberOfRetryAttempts(), e.getLastThrowable(), e.getWaitInterval().toMillis()))
                        .onError(e -> log.error("[resilience] retry '{}': gave up after {} attempt(s): {}",
                                e.getName(), e.getNumberOfRetryAttempts(), e.getLastThrowable().toString()));
            }

            @Override
            public void onEntryRemovedEvent(EntryRemovedEvent<Retry> event) {
            }

            @Override
            public void onEntryReplacedEvent(EntryReplacedEvent<Retry> event) {
            }
        };
    }

    @Bean
    RegistryEventConsumer<CircuitBreaker> circuitBreakerEventLogger() {
        return new RegistryEventConsumer<>() {
            @Override
            public void onEntryAddedEvent(EntryAddedEvent<CircuitBreaker> event) {
                event.getAddedEntry().getEventPublisher()
                        .onStateTransition(e -> log.warn("[resilience] circuit breaker '{}': {} -> {}",
                                e.getCircuitBreakerName(), e.getStateTransition().getFromState(),
                                e.getStateTransition().getToState()));
            }

            @Override
            public void onEntryRemovedEvent(EntryRemovedEvent<CircuitBreaker> event) {
            }

            @Override
            public void onEntryReplacedEvent(EntryReplacedEvent<CircuitBreaker> event) {
            }
        };
    }
}
