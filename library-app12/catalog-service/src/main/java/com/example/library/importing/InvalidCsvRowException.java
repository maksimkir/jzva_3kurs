package com.example.library.importing;

/** ЛР11 — рядок порушує правила; Spring Batch пропускає його (skip) і рахує в skipCount. */
public class InvalidCsvRowException extends RuntimeException {

    public InvalidCsvRowException(String reason) {
        super(reason);
    }
}
