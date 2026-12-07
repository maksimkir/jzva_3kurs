package com.example.library.reporting;

import com.example.library.entity.Book;
import com.example.library.order.BookOrder;
import com.example.library.order.BookOrderLine;
import com.example.library.order.OrderPricing;
import com.example.library.order.OrderProperties;
import com.example.library.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ЛР12 — справжні FreeMarker + openhtmltopdf + шрифт; PDF читається PDFBox-ом як текст.
 * Без Spring: DTO, шаблони і рендер перевіряються напряму.
 */
class DocumentRenderingTest {

    private final ReportProperties properties =
            new ReportProperties(ZoneId.of("Europe/Kyiv"), 500, "fonts/DejaVuSans.ttf", "fonts/DejaVuSans-Bold.ttf");
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:30:00Z"), ZoneOffset.UTC);
    private final DocumentFactory documents = new DocumentFactory(properties, clock);
    private final PdfRenderer pdf = new PdfRenderer(new ReportFonts(properties));
    private final TemplateRenderer templates = new TemplateRenderer();

    static BookOrder order() {
        BookOrder order = new BookOrder();
        setId(order, 42L);
        order.setCustomer("читач-user");
        order.setCurrency("UAH");
        order.setCreatedAt(Instant.parse("2026-01-01T10:00:00Z"));
        order.addLine(line("Чистий код", "Роберт Мартін", "9780132350884", "899.00", 2));
        order.addLine(line("Effective Java", "Joshua Bloch", "9780134685991", "1150.00", 3));
        OrderPricing.Totals t = OrderPricing.totals(order.getLines(),
                List.of(new OrderProperties.DiscountTier(3, 5), new OrderProperties.DiscountTier(5, 10)));
        order.setItemsCount(t.itemsCount());
        order.setSubtotal(t.subtotal());
        order.setDiscountPercent(t.discountPercent());
        order.setDiscountAmount(t.discountAmount());
        order.setTotal(t.total());
        return order;
    }

    private static BookOrderLine line(String title, String author, String isbn, String price, int qty) {
        BookOrderLine l = new BookOrderLine();
        l.setBookId(1L);
        l.setTitle(title);
        l.setAuthor(author);
        l.setIsbn(isbn);
        l.setUnitPrice(new BigDecimal(price));
        l.setQuantity(qty);
        l.setLineTotal(OrderPricing.lineTotal(new BigDecimal(price), qty));
        return l;
    }

    private static void setId(BookOrder order, Long id) {
        try {
            Field f = BookOrder.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(order, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void invoiceDto_datesInZoneAndTotalsComputedInJava() {
        OrderDocument doc = documents.invoice(order());

        assertThat(doc.number()).isEqualTo("ORD-000042");
        assertThat(doc.issuedAt()).isEqualTo("01.01.2026 12:00");     // 10:00 UTC -> Київ (UTC+2)
        assertThat(doc.zone()).isEqualTo("Europe/Kyiv");
        assertThat(doc.subtotal()).isEqualTo("5 248,00 грн");
        assertThat(doc.discountLabel()).isEqualTo("Знижка 10% (від 5 примірників)");
        assertThat(doc.discountAmount()).isEqualTo("−524,80 грн");
        assertThat(doc.total()).isEqualTo("4 723,20 грн");
        assertThat(doc.lines()).extracting(OrderDocument.Line::no).containsExactly(1, 2);
    }

    @Test
    void invoicePdf_headerTableTotals_ukrainianTextReadable_fontEmbedded() throws Exception {
        byte[] bytes = pdf.toPdf(templates.render(ReportService.INVOICE_TEMPLATE, documents.invoice(order())));

        assertThat(new String(bytes, 0, 5)).isEqualTo("%PDF-");
        String text = PdfTestSupport.pages(bytes).get(0);
        assertThat(text).contains("Рахунок на оплату", "ORD-000042", "01.01.2026 12:00", "Платник", "читач-user")
                .contains("Чистий код", "Роберт Мартін", "Effective Java")
                .contains("Разом (5 прим.)", "5 248,00 грн", "Знижка 10%", "До сплати", "4 723,20 грн")
                .contains("Сторінка 1 з 1");
        assertThat(PdfTestSupport.fontNames(bytes)).anyMatch(n -> n.contains("DejaVuSans"));
    }

    @Test
    void confirmationPdf_containsStoredNotice() throws Exception {
        byte[] bytes = pdf.toPdf(templates.render(ReportService.CONFIRMATION_TEMPLATE, documents.confirmation(order())));

        assertThat(PdfTestSupport.pages(bytes).get(0)).contains("Підтвердження замовлення", "збережено", "4 723,20 грн");
    }

    @Test
    void bookListPdf_pageNumbersAndTableHeaderOnEveryPage() throws Exception {
        List<Book> books = IntStream.rangeClosed(1, 150).mapToObj(i -> {
            Book b = new Book();
            b.setId((long) i);
            b.setTitle("Книга №" + i);
            b.setAuthor("Автор " + i);
            return b;
        }).toList();

        List<String> pages = PdfTestSupport.pages(pdf.toPdf(templates.render(ReportService.BOOK_LIST_TEMPLATE,
                documents.bookList(books, books.size()))));

        assertThat(pages).hasSizeGreaterThanOrEqualTo(3);
        for (int i = 0; i < pages.size(); i++) {
            assertThat(pages.get(i)).as("сторінка " + (i + 1))
                    .contains("Назва", "Автор", "ISBN")                            // заголовок таблиці повторюється
                    .contains("Сторінка " + (i + 1) + " з " + pages.size());        // номер сторінки
        }
        assertThat(pages.get(pages.size() - 1)).contains("Книга №150");
    }

    @Test
    void moreRowsThanLimit_clearErrorBeforeRendering() {
        BookRepository repo = Mockito.mock(BookRepository.class);
        when(repo.count()).thenReturn(501L);
        ReportService reports = new ReportService(documents, templates, pdf, repo, properties);

        assertThatThrownBy(reports::bookListPdf)
                .isInstanceOf(ReportTooLargeException.class)
                .hasMessageContaining("501").hasMessageContaining("500").hasMessageContaining("books.csv");
        verify(repo, never()).findAll(any(Pageable.class));
    }

    @Test
    void withinLimit_reportRendered() {
        BookRepository repo = Mockito.mock(BookRepository.class);
        when(repo.count()).thenReturn(0L);
        when(repo.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        assertThat(new ReportService(documents, templates, pdf, repo, properties).bookListPdf()).isNotEmpty();
    }

    @Test
    void templateError_throwsInsteadOfHalfEmptyDocument() {
        TemplateRenderer broken = new TemplateRenderer("/reports-broken");

        assertThatThrownBy(() -> broken.render("invoice.ftlh", documents.invoice(order())))
                .isInstanceOf(ReportRenderingException.class)
                .hasMessageContaining("thisFieldDoesNotExist");
    }

    @Test
    void invalidXhtml_pdfRenderingError_throws() {
        assertThatThrownBy(() -> pdf.toPdf("<html><body><p>не закритий тег</body>"))
                .isInstanceOf(ReportRenderingException.class);
    }

    @Test
    void fontCheckAtStartup_missingOrInvalidFontFails() {
        assertThatThrownBy(() -> new ReportFonts(new ReportProperties(ZoneId.of("UTC"), 1, "fonts/missing.ttf", "fonts/DejaVuSans-Bold.ttf")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("not found");
        assertThatThrownBy(() -> ReportFonts.load("reports/styles.ftl"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("not a valid TrueType");
    }
}
