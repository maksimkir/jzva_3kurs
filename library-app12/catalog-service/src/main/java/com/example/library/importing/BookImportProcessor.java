package com.example.library.importing;

import com.example.library.dto.BookDto;
import com.example.library.entity.Book;
import com.example.library.mapper.BookMapper;
import com.example.library.repository.BookRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * ЛР11 — processor імпорту: правила + «створити / оновити / пропустити незмінене».
 * <ol>
 *   <li>рік — число; далі ті самі правила, що й для REST (Bean Validation на BookDto, у т.ч. @ValidIsbnAndYear з ЛР3).
 *       Порушення -> {@link InvalidCsvRowException} -> рядок пропускається (skip);</li>
 *   <li>шукає існуючу книгу: за ISBN, а якщо його немає — за назвою й автором;</li>
 *   <li>немає -> нова книга; є і щось змінилось -> оновлена книга; є і нічого не змінилось -> {@code null}
 *       (Spring Batch відфільтровує такий рядок: filterCount, у writer він не потрапляє).</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
public class BookImportProcessor implements ItemProcessor<BookCsvRow, Book> {

    private final BookRepository books;
    private final BookMapper mapper;
    private final Validator validator;

    @Override
    public Book process(BookCsvRow row) {
        BookDto dto = toValidDto(row);
        Optional<Book> existing = dto.getIsbn() != null
                ? books.findFirstByIsbn(dto.getIsbn())
                : books.findFirstByIsbnIsNullAndTitleIgnoreCaseAndAuthorIgnoreCase(dto.getTitle(), dto.getAuthor());

        if (existing.isEmpty()) {
            return mapper.toEntity(dto);                       // новий запис
        }
        Book book = existing.get();
        if (sameData(book, dto)) {
            return null;                                       // незмінений -> відфільтровано
        }
        mapper.updateEntity(dto, book);                        // наявний -> оновлено
        return book;
    }

    private BookDto toValidDto(BookCsvRow row) {
        BookDto dto = new BookDto();
        dto.setTitle(blankToNull(row.getTitle()));
        dto.setAuthor(blankToNull(row.getAuthor()));
        dto.setIsbn(blankToNull(row.getIsbn()));
        dto.setDescription(blankToNull(row.getDescription()));
        String year = blankToNull(row.getPublishedYear());
        if (year != null) {
            try {
                dto.setPublishedYear(Integer.valueOf(year));
            } catch (NumberFormatException e) {
                throw new InvalidCsvRowException("publishedYear: '" + year + "' не є числом");
            }
        }
        Set<ConstraintViolation<BookDto>> violations = validator.validate(dto);
        if (!violations.isEmpty()) {
            throw new InvalidCsvRowException(violations.stream()
                    .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .map(v -> (v.getPropertyPath().toString().isEmpty() ? "" : v.getPropertyPath() + ": ") + v.getMessage())
                    .collect(Collectors.joining("; ")));
        }
        return dto;
    }

    private static boolean sameData(Book book, BookDto dto) {
        return Objects.equals(book.getTitle(), dto.getTitle())
                && Objects.equals(book.getAuthor(), dto.getAuthor())
                && Objects.equals(book.getIsbn(), dto.getIsbn())
                && Objects.equals(book.getPublishedYear(), dto.getPublishedYear())
                && Objects.equals(book.getDescription(), dto.getDescription());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
