package com.example.library.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** ЛР12 — тіло POST /api/orders: які книги і скільки примірників. */
public record CreateOrderRequest(@NotEmpty @Size(max = 50) List<@Valid @NotNull Line> lines) {

    public record Line(@NotNull Long bookId, @Min(1) @Max(100) int quantity) {
    }
}
