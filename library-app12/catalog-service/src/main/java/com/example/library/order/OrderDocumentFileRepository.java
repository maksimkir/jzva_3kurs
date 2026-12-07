package com.example.library.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderDocumentFileRepository extends JpaRepository<OrderDocumentFile, Long> {

    Optional<OrderDocumentFile> findByOrderIdAndDocType(Long orderId, String docType);
}
