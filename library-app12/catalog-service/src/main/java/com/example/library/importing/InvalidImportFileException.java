package com.example.library.importing;

/** ЛР11 — недопустиме ім'я файлу (path traversal тощо) -> 400. */
public class InvalidImportFileException extends RuntimeException {
    public InvalidImportFileException(String message) {
        super(message);
    }
}
