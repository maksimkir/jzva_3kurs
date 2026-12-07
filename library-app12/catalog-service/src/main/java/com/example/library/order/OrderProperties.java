package com.example.library.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * ЛР12 — правила замовлення (application.yml, префікс {@code library.orders}).
 *
 * @param currency  валюта цін book-info-service
 * @param discounts знижки за кількістю примірників: діє найбільша, для якої набрано minItems
 */
@Validated
@ConfigurationProperties(prefix = "library.orders")
public record OrderProperties(@NotBlank String currency, @NotNull List<@Valid DiscountTier> discounts) {

    public record DiscountTier(@Min(1) int minItems, @Min(0) @Max(100) int percent) {
    }
}
