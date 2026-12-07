package com.example.notification.store;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

    List<ProcessedEvent> findTop50ByOrderByProcessedAtDesc();
}
