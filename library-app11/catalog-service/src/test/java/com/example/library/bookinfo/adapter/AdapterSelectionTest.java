package com.example.library.bookinfo.adapter;

import com.example.library.bookinfo.AvailabilityLookup;
import com.example.library.bookinfo.PriceLookup;
import com.example.library.bookinfo.RatingLookup;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ЛР9 — вибір адаптера властивістю library.book-info.transport.
 * http / grpc -> відповідний адаптер для всіх трьох портів; невідоме значення або відсутній тайм-аут -> контекст не стартує.
 */
class AdapterSelectionTest {

    @Configuration
    @EnableConfigurationProperties(BookInfoClientProperties.class)
    @Import(BookInfoAdapterConfig.class)
    static class Wiring {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
            .withUserConfiguration(Wiring.class)
            .withPropertyValues(
                    "library.book-info.http.base-url=http://localhost:8082",
                    "library.book-info.http.connect-timeout=1s",
                    "library.book-info.http.read-timeout=2s",
                    "library.book-info.grpc.target=localhost:9092",
                    "library.book-info.grpc.deadline=2s");

    @Test
    void transportHttp_allPortsServedByHttpAdapter() {
        runner.withPropertyValues("library.book-info.transport=http").run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(BookInfoAdapter.class);
            assertThat(context.getBean(RatingLookup.class)).isInstanceOf(HttpBookInfoAdapter.class);
            assertThat(context.getBean(AvailabilityLookup.class)).isInstanceOf(HttpBookInfoAdapter.class);
            assertThat(context.getBean(PriceLookup.class)).isInstanceOf(HttpBookInfoAdapter.class);
        });
    }

    @Test
    void transportGrpc_allPortsServedByGrpcAdapter() {
        runner.withPropertyValues("library.book-info.transport=grpc").run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(BookInfoAdapter.class);
            assertThat(context.getBean(RatingLookup.class)).isInstanceOf(GrpcBookInfoAdapter.class);
            assertThat(context.getBean(PriceLookup.class)).isInstanceOf(GrpcBookInfoAdapter.class);
        });
    }

    @Test
    void unknownTransport_applicationFailsToStart() {
        runner.withPropertyValues("library.book-info.transport=soap").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("library.book-info");
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("Transport.soap");
        });
    }

    @Test
    void missingDeadline_applicationFailsToStart() {
        runner.withPropertyValues("library.book-info.transport=grpc", "library.book-info.grpc.deadline=").run(context ->
                assertThat(context).hasFailed());
    }
}
