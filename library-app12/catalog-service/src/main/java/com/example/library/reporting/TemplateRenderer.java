package com.example.library.reporting;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import freemarker.template.TemplateExceptionHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * ЛР12 — FreeMarker: шаблон + DTO -> XHTML.
 * <ul>
 *   <li>шаблони в {@code classpath:/reports}, {@code .ftlh} — HTML з автоматичним екрануванням;</li>
 *   <li>RETHROW — помилка шаблону (немає змінної тощо) стає винятком, а не текстом посеред документа;</li>
 *   <li>HTML збирається ПОВНІСТЮ в пам'яті (StringWriter): у відповідь нічого не йде, поки рендер не завершився.</li>
 * </ul>
 */
@Component
public class TemplateRenderer {

    private final Configuration freemarker;

    public TemplateRenderer() {
        this("/reports");
    }

    TemplateRenderer(String templateRoot) {
        freemarker = new Configuration(Configuration.VERSION_2_3_34);
        freemarker.setClassForTemplateLoading(TemplateRenderer.class, templateRoot);
        freemarker.setDefaultEncoding(StandardCharsets.UTF_8.name());
        freemarker.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        freemarker.setLogTemplateExceptions(false);
        freemarker.setWrapUncheckedExceptions(true);
        freemarker.setFallbackOnNullLoopVariable(false);
    }

    public String render(String templateName, Object document) {
        try {
            Template template = freemarker.getTemplate(templateName);
            StringWriter out = new StringWriter();
            template.process(Map.of("doc", document), out);
            return out.toString();
        } catch (IOException | TemplateException | RuntimeException e) {
            throw new ReportRenderingException("Template " + templateName + " failed: " + e.getMessage(), e);
        }
    }
}
