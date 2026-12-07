package com.example.library.importing;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * ЛР11 — захист від path traversal: клієнт передає лише ІМ'Я файлу, а файл шукається тільки в каталозі імпорту.
 * <ol>
 *   <li>ім'я — лише літери/цифри/{@code . _ -}, закінчується на {@code .csv}: ні {@code /}, ні {@code \}, ні {@code ..} на початку;</li>
 *   <li>шлях нормалізується і має лишатися всередині каталогу (startsWith);</li>
 *   <li>реальний шлях (після розкриття символьних посилань) теж має бути всередині каталогу.</li>
 * </ol>
 */
public final class ImportFiles {

    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,120}\\.csv");

    private ImportFiles() {
    }

    /** @return безпечний шлях до наявного файлу всередині {@code directory} */
    public static Path resolve(Path directory, String fileName) {
        if (fileName == null || !SAFE_NAME.matcher(fileName).matches()) {
            throw new InvalidImportFileException("Недопустиме ім'я файлу: дозволено лише ім'я .csv без шляху (літери, цифри, . _ -)");
        }
        Path base = directory.toAbsolutePath().normalize();
        Path file = base.resolve(fileName).normalize();
        if (!file.startsWith(base)) {
            throw new InvalidImportFileException("Файл поза каталогом імпорту");
        }
        if (!Files.isRegularFile(file)) {
            throw new ImportFileNotFoundException("Файл " + fileName + " не знайдено в каталозі імпорту");
        }
        try {
            if (!file.toRealPath().startsWith(base.toRealPath())) {
                throw new InvalidImportFileException("Файл поза каталогом імпорту");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    /** SHA-256 вмісту — разом з іменем визначає «той самий файл» для повторного імпорту. Читає потоком (файл може бути великим). */
    public static String sha256(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
