package com.example.library.reporting;

/** Доступ тестам з інших пакетів до шаблонів з навмисною помилкою (src/test/resources/reports-broken). */
public final class TemplateRendererTestAccess {
    private TemplateRendererTestAccess() {
    }

    public static TemplateRenderer broken() {
        return new TemplateRenderer("/reports-broken");
    }
}
