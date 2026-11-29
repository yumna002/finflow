package com.example.finflow.modules.transaction.repository;

import com.example.finflow.modules.transaction.entity.Transaction;
import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    Optional<Transaction> findByUser_IdAndIdempotencyKey(Long userId, String idempotencyKey);

    Optional<Transaction> findByReferenceAndUser_Id(String reference, Long userId);

    Page<Transaction> findAllByUser_Id(Long userId, Pageable pageable);

    @Query("""
        select coalesce(sum(t.amount), 0)
        from Transaction t
        where t.wallet.id = :walletId
            and t.transactionType = :transactionType
            and t.transactionStatus in :statuses
        """)
    BigDecimal sumAmountsByWalletIdAndTransactionTypeAndStatuses(
        @Param("walletId") Long walletId,
        @Param("transactionType") TransactionType transactionType,
        @Param("statuses") Collection<TransactionStatus> statuses
    );
}
