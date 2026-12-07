package com.example.library.importing;

/** ЛР11 — файлу з таким іменем у каталозі імпорту немає -> 404. */
public class ImportFileNotFoundException extends RuntimeException {
    public ImportFileNotFoundException(String message) {
        super(message);
    }
}
