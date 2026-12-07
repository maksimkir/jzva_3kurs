package com.example.library.order;

/** ЛР12 — замовлення неможливо оформити (напр., для книги немає ціни) -> 422. */
public class OrderValidationException extends RuntimeException {
    public OrderValidationException(String message) {
        super(message);
    }
}
