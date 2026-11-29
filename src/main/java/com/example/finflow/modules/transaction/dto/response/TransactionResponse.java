package com.example.finflow.modules.transaction.dto.response;

import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(
    String reference,
    TransactionType transactionType,
    BigDecimal amount,
    WalletCurrency currency,
    TransactionStatus transactionStatus,
    String providerReference,
    String failureReason,
    Instant createdAt,
    Instant updatedAt
) {
}
