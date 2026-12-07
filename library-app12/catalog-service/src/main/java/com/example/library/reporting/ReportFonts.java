package com.example.library.reporting;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import lombok.extern.slf4j.Slf4j;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * ЛР12 — шрифт з кирилицею для PDF. Стандартні шрифти PDF (Helvetica тощо) українських літер не мають —
 * тому DejaVu Sans вбудовується в кожен документ.
 * <p>
 * ПЕРЕВІРКА ПІД ЧАС СТАРТУ: файл є, це справжній TrueType і в ньому є гліфи «Ї», «є», «ґ».
 * Інакше застосунок не стартує з чітким повідомленням (краще впасти одразу, ніж видавати PDF із квадратиками).
 */
@Slf4j
@Component
public class ReportFonts {

    public static final String FAMILY = "DejaVu Sans";
    private static final String CHECK = "ЇєґІЖ";

    private final byte[] regular;
    private final byte[] bold;

    public ReportFonts(ReportProperties properties) {
        this.regular = load(properties.fontRegular());
        this.bold = load(properties.fontBold());
        log.info("[reporting] fonts checked: {} and {} contain Ukrainian glyphs", properties.fontRegular(), properties.fontBold());
    }

    /** Реєструє шрифти в рендерері; subset = true — у PDF потрапляють лише використані гліфи. */
    public void register(PdfRendererBuilder builder) {
        builder.useFont(() -> new ByteArrayInputStream(regular), FAMILY, 400, PdfRendererBuilder.FontStyle.NORMAL, true);
        builder.useFont(() -> new ByteArrayInputStream(bold), FAMILY, 700, PdfRendererBuilder.FontStyle.NORMAL, true);
    }

    static byte[] load(String classpathLocation) {
        ClassPathResource resource = new ClassPathResource(classpathLocation);
        if (!resource.exists()) {
            throw new IllegalStateException("PDF font not found on classpath: " + classpathLocation
                    + " — Ukrainian text in PDF would be unreadable");
        }
        try (InputStream in = resource.getInputStream()) {
            byte[] bytes = in.readAllBytes();
            TrueTypeFont font = new TTFParser().parse(new RandomAccessReadBuffer(bytes));
            try (font) {
                for (char c : CHECK.toCharArray()) {
                    if (font.getUnicodeCmapLookup().getGlyphId(c) == 0) {
                        throw new IllegalStateException("PDF font " + classpathLocation + " has no glyph for '" + c + "'");
                    }
                }
            }
            return bytes;
        } catch (IOException e) {
            throw new IllegalStateException("PDF font " + classpathLocation + " is not a valid TrueType font", e);
        }
    }
}
