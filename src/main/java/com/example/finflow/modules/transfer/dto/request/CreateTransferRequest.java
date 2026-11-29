package com.example.finflow.modules.transfer.dto.request;

import com.example.finflow.modules.wallet.enums.WalletCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

//validate the receiver, amount, and currency supplied for a transfer
public record CreateTransferRequest(
    @NotNull(message = "Receiver user ID is required")
    @Positive(message = "Receiver user ID must be positive")
    Long receiverUserId,

    @NotNull(message = "Transfer amount is required")
    @DecimalMin(value = "0.00", inclusive = false, message = "Transfer amount must be greater than zero")
    @Digits(integer = 17, fraction = 2, message = "Transfer amount must have at most 17 integer digits and 2 decimal places")
    BigDecimal amount,

    @NotNull(message = "Currency is required")
    WalletCurrency currency
) {
}
