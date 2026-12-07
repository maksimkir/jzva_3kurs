package com.example.library.order;

import com.example.library.reporting.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * ЛР12 — замовлення і документи до нього (потрібен JWT; читач бачить лише свої замовлення).
 * <ul>
 *   <li>{@code POST /api/orders} — оформити (ціни з book-info-service, знижка, підсумки);</li>
 *   <li>{@code GET /api/orders/{id}/invoice.pdf} — рахунок (генерується щоразу);</li>
 *   <li>{@code GET /api/orders/{id}/confirmation.pdf} — підтвердження: генерується ОДИН раз і зберігається.</li>
 * </ul>
 * PDF віддається лише цілим масивом байтів після успішного рендеру; помилка -> JSON-помилка, а не файл.
 */
@RestController
@RequiredArgsConstructor
public class OrderController {

    public static final String SOURCE_HEADER = "X-Document-Source";

    private final OrderService orders;
    private final ReportService reports;
    private final StoredDocumentService storedDocuments;

    @PostMapping("/api/orders")
    public ResponseEntity<OrderView> create(@Valid @RequestBody CreateOrderRequest request) {
        BookOrder order = orders.create(request);
        return ResponseEntity.created(URI.create("/api/orders/" + order.getId())).body(OrderView.of(order));
    }

    @GetMapping("/api/orders/{id}")
    public OrderView get(@PathVariable Long id) {
        return OrderView.of(orders.get(id));
    }

    @GetMapping("/api/orders/{id}/invoice.pdf")
    public ResponseEntity<byte[]> invoice(@PathVariable Long id) {
        BookOrder order = orders.get(id);
        return pdf(reports.invoicePdf(order), "invoice-" + order.getNumber() + ".pdf").build(order, null);
    }

    @GetMapping("/api/orders/{id}/confirmation.pdf")
    public ResponseEntity<byte[]> confirmation(@PathVariable Long id) {
        BookOrder order = orders.get(id);
        StoredDocumentService.StoredDocument doc = storedDocuments.confirmation(order);
        return pdf(doc.content(), "confirmation-" + order.getNumber() + ".pdf").build(order, doc);
    }

    private static PdfResponse pdf(byte[] bytes, String fileName) {
        return new PdfResponse(bytes, fileName);
    }

    private record PdfResponse(byte[] bytes, String fileName) {
        ResponseEntity<byte[]> build(BookOrder order, StoredDocumentService.StoredDocument stored) {
            ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.OK)
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(fileName).build().toString());
            if (stored != null) {
                response.eTag("\"" + stored.sha256() + "\"")
                        .header(SOURCE_HEADER, stored.generatedNow() ? "generated" : "stored")
                        .header("X-Document-Stored-At", String.valueOf(stored.storedAt()));
            }
            return response.body(bytes);
        }
    }
}
