package com.example.library.order;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** ЛР12 — підсумки й знижки обчислюються в Java (unit). */
class OrderPricingTest {

    private static final List<OrderProperties.DiscountTier> TIERS =
            List.of(new OrderProperties.DiscountTier(3, 5), new OrderProperties.DiscountTier(5, 10));

    private static BookOrderLine line(String price, int qty) {
        BookOrderLine l = new BookOrderLine();
        l.setUnitPrice(new BigDecimal(price));
        l.setQuantity(qty);
        l.setLineTotal(OrderPricing.lineTotal(new BigDecimal(price), qty));
        return l;
    }

    @Test
    void lessThanThreeItems_noDiscount() {
        OrderPricing.Totals t = OrderPricing.totals(List.of(line("899.00", 1), line("749.00", 1)), TIERS);

        assertThat(t.itemsCount()).isEqualTo(2);
        assertThat(t.subtotal()).isEqualByComparingTo("1648.00");
        assertThat(t.discountPercent()).isZero();
        assertThat(t.total()).isEqualByComparingTo("1648.00");
    }

    @Test
    void threeItems_fivePercent_roundedToKopecks() {
        OrderPricing.Totals t = OrderPricing.totals(List.of(line("333.33", 3)), TIERS);

        assertThat(t.subtotal()).isEqualByComparingTo("999.99");
        assertThat(t.discountPercent()).isEqualTo(5);
        assertThat(t.discountAmount()).isEqualByComparingTo("50.00");   // 49.9995 -> 50.00
        assertThat(t.total()).isEqualByComparingTo("949.99");
    }

    @Test
    void fiveOrMoreItems_biggestDiscountWins() {
        OrderPricing.Totals t = OrderPricing.totals(List.of(line("899.00", 2), line("1150.00", 3)), TIERS);

        assertThat(t.itemsCount()).isEqualTo(5);
        assertThat(t.discountPercent()).isEqualTo(10);
        assertThat(t.subtotal()).isEqualByComparingTo("5248.00");
        assertThat(t.discountAmount()).isEqualByComparingTo("524.80");
        assertThat(t.total()).isEqualByComparingTo("4723.20");
    }
}
