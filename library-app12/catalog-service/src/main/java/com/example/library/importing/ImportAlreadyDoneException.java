package com.example.library.importing;

/** ЛР11 — цей самий файл (ім'я + вміст) уже імпортовано або імпортується зараз -> 409. */
public class ImportAlreadyDoneException extends RuntimeException {
    public ImportAlreadyDoneException(String message) {
        super(message);
    }
}
