package com.example.library.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** ЛР12 — замовлення у відповіді API (не entity). */
public record OrderView(Long id, String number, String customer, Instant createdAt, List<Line> lines, int itemsCount,
                        BigDecimal subtotal, int discountPercent, BigDecimal discountAmount, BigDecimal total, String currency) {

    public record Line(Long bookId, String title, String author, String isbn, BigDecimal unitPrice, int quantity,
                       BigDecimal lineTotal) {
    }

    static OrderView of(BookOrder o) {
        return new OrderView(o.getId(), o.getNumber(), o.getCustomer(), o.getCreatedAt(),
                o.getLines().stream().map(l -> new Line(l.getBookId(), l.getTitle(), l.getAuthor(), l.getIsbn(),
                        l.getUnitPrice(), l.getQuantity(), l.getLineTotal())).toList(),
                o.getItemsCount(), o.getSubtotal(), o.getDiscountPercent(), o.getDiscountAmount(), o.getTotal(), o.getCurrency());
    }
}
