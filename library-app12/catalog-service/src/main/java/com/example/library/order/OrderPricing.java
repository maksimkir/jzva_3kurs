package com.example.library.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/**
 * ЛР12 — усі грошові обчислення замовлення — у Java (шаблон документа лише показує готові числа).
 * <ul>
 *   <li>сума рядка = ціна × кількість;</li>
 *   <li>знижка — найбільший відсоток, для якого кількість примірників ≥ minItems;</li>
 *   <li>сума знижки = підсумок × відсоток / 100, округлення до копійок HALF_UP;</li>
 *   <li>до сплати = підсумок − знижка.</li>
 * </ul>
 */
public final class OrderPricing {

    public record Totals(int itemsCount, BigDecimal subtotal, int discountPercent, BigDecimal discountAmount, BigDecimal total) {
    }

    private OrderPricing() {
    }

    public static BigDecimal lineTotal(BigDecimal unitPrice, int quantity) {
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }

    public static Totals totals(List<BookOrderLine> lines, List<OrderProperties.DiscountTier> tiers) {
        int items = lines.stream().mapToInt(BookOrderLine::getQuantity).sum();
        BigDecimal subtotal = lines.stream().map(BookOrderLine::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        int percent = tiers.stream()
                .filter(t -> items >= t.minItems())
                .max(Comparator.comparingInt(OrderProperties.DiscountTier::percent))
                .map(OrderProperties.DiscountTier::percent)
                .orElse(0);
        BigDecimal discount = subtotal.multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return new Totals(items, subtotal, percent, discount, subtotal.subtract(discount));
    }
}
