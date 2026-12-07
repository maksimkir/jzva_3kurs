package com.example.library.order;

import com.example.library.audit.AuditableEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * ЛР12 — замовлення книг читачем. Ціни й підсумки ЗАФІКСОВАНІ на момент замовлення (рахунок не зміниться,
 * якщо ціна в book-info-service зміниться потім). Хто і коли створив — audit fields (ЛР11).
 */
@Entity
@Table(name = "book_orders")
@Getter
@Setter
@NoArgsConstructor
public class BookOrder extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Хто замовив (username із SecurityContext). */
    @Column(nullable = false)
    private String customer;

    @Column(name = "items_count", nullable = false)
    private int itemsCount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "discount_percent", nullable = false)
    private int discountPercent;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(nullable = false, length = 3)
    private String currency;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<BookOrderLine> lines = new ArrayList<>();

    public void addLine(BookOrderLine line) {
        line.setOrder(this);
        lines.add(line);
    }

    /** Номер для документів: ORD-000042. */
    public String getNumber() {
        return "ORD-%06d".formatted(id);
    }
}
