package com.example.finflow.modules.transaction.repository;

import com.example.finflow.modules.transaction.entity.Transaction;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    Optional<Transaction> findByUser_IdAndIdempotencyKey(Long userId, String idempotencyKey);

    Optional<Transaction> findByReferenceAndUser_Id(String reference, Long userId);

    Page<Transaction> findAllByUser_Id(Long userId, Pageable pageable);
}
