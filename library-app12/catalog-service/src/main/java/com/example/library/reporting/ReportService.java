package com.example.library.reporting;

import com.example.library.entity.Book;
import com.example.library.order.BookOrder;
import com.example.library.repository.BookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * ЛР12 — PDF-документи: DTO (DocumentFactory) -> HTML (FreeMarker) -> PDF (openhtmltopdf).
 * Кожен крок завершується повністю до наступного; помилка будь-якого — виняток, а не частковий файл.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    public static final String INVOICE_TEMPLATE = "invoice.ftlh";
    public static final String CONFIRMATION_TEMPLATE = "order-confirmation.ftlh";
    public static final String BOOK_LIST_TEMPLATE = "book-list.ftlh";

    private final DocumentFactory documents;
    private final TemplateRenderer templates;
    private final PdfRenderer pdf;
    private final BookRepository books;
    private final ReportProperties properties;

    public byte[] invoicePdf(BookOrder order) {
        return pdf.toPdf(templates.render(INVOICE_TEMPLATE, documents.invoice(order)));
    }

    public byte[] confirmationPdf(BookOrder order) {
        return pdf.toPdf(templates.render(CONFIRMATION_TEMPLATE, documents.confirmation(order)));
    }

    /** Адмін-звіт зі списком книг; більше за ліміт — {@link ReportTooLargeException} ще ДО рендерингу. */
    @Transactional(readOnly = true)
    public byte[] bookListPdf() {
        long count = books.count();
        if (count > properties.listMaxRows()) {
            throw new ReportTooLargeException(count, properties.listMaxRows());
        }
        List<Book> all = books.findAll(PageRequest.of(0, properties.listMaxRows(), Sort.by("id"))).getContent();
        return pdf.toPdf(templates.render(BOOK_LIST_TEMPLATE, documents.bookList(all, count)));
    }
}
