package com.example.finflow.modules.transaction.mapper;

import com.example.finflow.modules.transaction.dto.response.TransactionResponse;
import com.example.finflow.modules.transaction.entity.Transaction;
import org.springframework.stereotype.Component;

@Component
public class TransactionMapper {

    public TransactionResponse toResponse(Transaction transaction) {
        return new TransactionResponse(
            transaction.getReference(),
            transaction.getTransactionType(),
            transaction.getAmount(),
            transaction.getCurrency(),
            transaction.getTransactionStatus(),
            transaction.getProviderReference(),
            transaction.getFailureReason(),
            transaction.getCreatedAt(),
            transaction.getUpdatedAt()
        );
    }
}
