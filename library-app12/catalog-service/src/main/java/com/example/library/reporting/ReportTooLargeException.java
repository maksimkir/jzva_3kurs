package com.example.library.reporting;

/** ЛР12 — записів більше за ліміт PDF-звіту -> 422 з поясненням. */
public class ReportTooLargeException extends RuntimeException {

    public ReportTooLargeException(long rows, int limit) {
        super("У звіті " + rows + " записів, а PDF-звіт обмежено " + limit + " рядками (library.reporting.list-max-rows). "
                + "Для повного списку скористайтеся CSV-експортом: GET /api/admin/reports/books.csv");
    }
}
