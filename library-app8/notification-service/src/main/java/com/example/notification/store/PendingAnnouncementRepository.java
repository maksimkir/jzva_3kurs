package com.example.notification.store;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PendingAnnouncementRepository extends JpaRepository<PendingAnnouncement, Long> {

    boolean existsByBookId(Long bookId);

    Optional<PendingAnnouncement> findByBookId(Long bookId);

    /** Дайджест: ще не анонсовані і не скасовані (ЛР8: видалені з каталогу книги не анонсуємо). */
    List<PendingAnnouncement> findByAnnouncedAtIsNullAndCancelledAtIsNullOrderByIdAsc(Pageable pageable);

    List<PendingAnnouncement> findAllByOrderByIdAsc();
}
