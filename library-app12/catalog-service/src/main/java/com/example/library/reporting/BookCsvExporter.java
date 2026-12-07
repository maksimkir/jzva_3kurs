package com.example.library.reporting;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * ЛР12 — CSV-експорт усього каталогу для роботи в таблицях (Excel / Google Sheets).
 * ПОТОКОВО: рядки читаються курсором БД (fetchSize) і одразу пишуться у відповідь — у пам'яті весь список не тримається,
 * тому ліміту рядків тут немає і великий експорт не «кладе» сервіс.
 * UTF-8 з BOM — щоб Excel правильно показав кирилицю.
 */
@Component
@RequiredArgsConstructor
public class BookCsvExporter {

    private static final int FETCH_SIZE = 500;

    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactionManager;

    public void export(OutputStream out) {
        Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setReadOnly(true); // PostgreSQL використовує курсор (fetchSize) лише в транзакції
        tx.executeWithoutResult(status -> {
            try {
                writer.write('\uFEFF');
                writer.write("id,title,author,isbn,published_year,created_by,updated_at\r\n");
                JdbcTemplate cursor = new JdbcTemplate(jdbc.getDataSource());
                cursor.setFetchSize(FETCH_SIZE);
                cursor.query("select id, title, author, isbn, published_year, created_by, updated_at from books order by id", rs -> {
                    try {
                        writer.write(rs.getLong("id") + "," + csv(rs.getString("title")) + "," + csv(rs.getString("author")) + ","
                                + csv(rs.getString("isbn")) + "," + csv(rs.getString("published_year")) + ","
                                + csv(rs.getString("created_by")) + "," + csv(rs.getString("updated_at")) + "\r\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
                writer.flush();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** RFC 4180: поле в лапках, якщо є кома / лапки / перенос; лапки подвоюються. */
    static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
