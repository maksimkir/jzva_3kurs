package com.example.library.entity;

import com.example.library.audit.AuditableEntity;
import org.hibernate.annotations.Generated;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.hibernate.generator.EventType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * ЛР11: audit fields (AuditableEntity) + історія змін через Hibernate Envers (@Audited -> таблиця books_aud).
 */
@Audited
@Entity
@Table(name = "books")
@Getter
@Setter
@NoArgsConstructor
public class Book extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String author;

    @Column(length = 20)
    private String isbn;

    @Column(name = "published_year")
    private Integer publishedYear;

    @Column(length = 2000)
    private String description;

    /**
     * ЛР11, завдання 14 — версія рядка, яку веде БАЗА ДАНИХ: тригер PostgreSQL trg_books_row_version
     * збільшує її при кожному UPDATE (changeset 011). Hibernate лише читає значення після запису (@Generated).
     * <p>
     * {@code @NotAudited} — в історію Envers НЕ потрапляє: це технічний лічильник, а номер і порядок версій
     * Envers і так зберігає в ревізії (rev). Дублювати його в books_aud — зайві дані без цінності для власника.
     */
    @NotAudited
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "row_version", insertable = false, updatable = false)
    private Long rowVersion;
}
