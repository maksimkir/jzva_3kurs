package com.example.library.audit;

import com.example.library.entity.AuditRevision;

import com.example.library.entity.Book;
import com.example.library.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * ЛР11 — історія книги з Hibernate Envers: КОЖНА версія (ADD / MOD / DEL), її автор і час ревізії.
 * Працює і для вже видаленої книги (store_data_at_delete=true — у DEL-версії видно, що саме видалили).
 */
@Service
@RequiredArgsConstructor
public class BookHistoryService {

    /** Одна версія книги. */
    public record BookRevisionView(int revision, String type, Instant changedAt, String changedBy,
                                   String title, String author, String isbn, Integer publishedYear, String description) {
    }

    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<BookRevisionView> history(Long bookId) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = AuditReaderFactory.get(entityManager).createQuery()
                .forRevisionsOfEntity(Book.class, false, true)   // [сутність, ревізія, тип], разом із видаленнями
                .add(AuditEntity.id().eq(bookId))
                .addOrder(AuditEntity.revisionNumber().asc())
                .getResultList();
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("No history for book with id " + bookId);
        }
        return rows.stream().map(BookHistoryService::toView).toList();
    }

    private static BookRevisionView toView(Object[] row) {
        Book book = (Book) row[0];
        AuditRevision revision = (AuditRevision) row[1];
        RevisionType type = (RevisionType) row[2];
        return new BookRevisionView(revision.getId(), type.name(), Instant.ofEpochMilli(revision.getTimestamp()),
                revision.getUsername(), book.getTitle(), book.getAuthor(), book.getIsbn(), book.getPublishedYear(),
                book.getDescription());
    }
}
