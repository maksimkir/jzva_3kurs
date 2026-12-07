package com.example.library.reporting;

/** ЛР12 — помилка шаблону або рендерингу. Клієнт отримує помилку (500), а не напівпорожній файл. */
public class ReportRenderingException extends RuntimeException {
    public ReportRenderingException(String message, Throwable cause) {
        super(message, cause);
    }
}
