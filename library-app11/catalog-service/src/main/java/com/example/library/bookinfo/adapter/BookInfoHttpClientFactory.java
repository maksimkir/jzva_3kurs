package com.example.library.bookinfo.adapter;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.net.http.HttpClient;

/**
 * ЛР9 — створює реалізацію декларативного клієнта {@link BookInfoHttpClient} поверх RestClient
 * з адресою і ЯВНИМИ тайм-аутами з конфігурації.
 */
final class BookInfoHttpClientFactory {

    private BookInfoHttpClientFactory() {
    }

    static BookInfoHttpClient create(RestClient.Builder builder, BookInfoClientProperties.Http http) {
        HttpClient jdkClient = HttpClient.newBuilder()
                .connectTimeout(http.connectTimeout())          // тайм-аут з'єднання
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(jdkClient);
        requestFactory.setReadTimeout(http.readTimeout());     // тайм-аут читання

        RestClient restClient = builder.clone()
                .baseUrl(http.baseUrl())
                .requestFactory(requestFactory)
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))   // інтерфейс -> реалізація
                .build()
                .createClient(BookInfoHttpClient.class);
    }
}
