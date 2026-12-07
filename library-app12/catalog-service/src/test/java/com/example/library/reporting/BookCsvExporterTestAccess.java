package com.example.library.reporting;

public final class BookCsvExporterTestAccess {
    private BookCsvExporterTestAccess() {
    }

    public static String csv(String value) {
        return BookCsvExporter.csv(value);
    }
}
