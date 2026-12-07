package com.example.library.reporting;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;

/**
 * ЛР12 — openhtmltopdf: XHTML -> PDF у масив байтів. Документ віддається клієнту лише ПІСЛЯ успішного рендеру;
 * будь-яка помилка -> {@link ReportRenderingException} (клієнт отримає 500 з поясненням, а не обрізаний файл).
 */
@Component
@RequiredArgsConstructor
public class PdfRenderer {

    private final ReportFonts fonts;

    public byte[] toPdf(String xhtml) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            fonts.register(builder);
            builder.withHtmlContent(xhtml, null);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (Exception e) {
            throw new ReportRenderingException("PDF rendering failed: " + e.getMessage(), e);
        }
    }
}
