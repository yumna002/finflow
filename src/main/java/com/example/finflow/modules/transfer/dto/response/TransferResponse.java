package com.example.finflow.modules.transfer.dto.response;

import com.example.finflow.modules.transfer.enums.TransferStatus;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import java.math.BigDecimal;
import java.time.Instant;

//represent transfer details returned by the transfer API
public record TransferResponse(
    String reference,
    Long senderUserId,
    Long receiverUserId,
    BigDecimal amount,
    WalletCurrency currency,
    TransferStatus transferStatus,
    Instant createdAt,
    Instant updatedAt
) {
}
