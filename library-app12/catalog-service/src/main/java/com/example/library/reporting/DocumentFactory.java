package com.example.library.reporting;

import com.example.library.audit.CurrentAuditor;
import com.example.library.entity.Book;
import com.example.library.order.BookOrder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ЛР12 — перетворює entity на DTO для друку. ТУТ (у Java), а не в шаблоні:
 * переведення часу в пояс {@code library.reporting.zone}, формат дат і грошей, текст знижки, нумерація рядків.
 */
@Component
@RequiredArgsConstructor
public class DocumentFactory {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ReportProperties properties;
    private final Clock clock;

    public OrderDocument invoice(BookOrder order) {
        return orderDocument("Рахунок на оплату", order);
    }

    public OrderDocument confirmation(BookOrder order) {
        return orderDocument("Підтвердження замовлення", order);
    }

    private OrderDocument orderDocument(String title, BookOrder order) {
        AtomicInteger no = new AtomicInteger();
        List<OrderDocument.Line> lines = order.getLines().stream()
                .map(l -> new OrderDocument.Line(no.incrementAndGet(), l.getTitle(), l.getAuthor(),
                        l.getIsbn() == null ? "—" : l.getIsbn(), money(l.getUnitPrice(), order.getCurrency()),
                        l.getQuantity(), money(l.getLineTotal(), order.getCurrency())))
                .toList();
        String discountLabel = order.getDiscountPercent() == 0
                ? "Знижка (немає)"
                : "Знижка " + order.getDiscountPercent() + "% (від " + order.getItemsCount() + " примірників)";
        return new OrderDocument(title, order.getNumber(), dateTime(order.getCreatedAt()), properties.zone().getId(),
                order.getCustomer(), lines, order.getItemsCount(),
                money(order.getSubtotal(), order.getCurrency()), discountLabel,
                "−" + money(order.getDiscountAmount(), order.getCurrency()),
                money(order.getTotal(), order.getCurrency()),
                "Ціни зафіксовано на момент оформлення замовлення",
                dateTime(clock.instant()));
    }

    public BookListDocument bookList(List<Book> books, long totalRows) {
        AtomicInteger no = new AtomicInteger();
        List<BookListDocument.Row> rows = books.stream()
                .map(b -> new BookListDocument.Row(no.incrementAndGet(), b.getId(), b.getTitle(), b.getAuthor(),
                        b.getIsbn() == null ? "—" : b.getIsbn(),
                        b.getPublishedYear() == null ? "—" : String.valueOf(b.getPublishedYear()),
                        b.getCreatedBy() == null ? "—" : b.getCreatedBy(),
                        b.getUpdatedAt() == null ? "—" : dateTime(b.getUpdatedAt())))
                .toList();
        return new BookListDocument("Каталог книг бібліотеки", dateTime(clock.instant()) + " (" + properties.zone().getId() + ")",
                CurrentAuditor.resolve(), totalRows, rows);
    }

    String dateTime(Instant instant) {
        return instant == null ? "—" : DATE_TIME.format(instant.atZone(properties.zone()));
    }

    /** 1150.00 UAH -> «1 150,00 грн». */
    static String money(BigDecimal amount, String currency) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("uk-UA"));
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        String suffix = "UAH".equals(currency) ? "грн" : currency;
        return format.format(amount) + " " + suffix;
    }
}
