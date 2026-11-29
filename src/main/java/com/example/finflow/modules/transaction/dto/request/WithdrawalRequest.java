package com.example.finflow.modules.transaction.dto.request;

import com.example.finflow.modules.wallet.enums.WalletCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record WithdrawalRequest(
    @NotNull(message = "Withdrawal amount is required")
    @DecimalMin(value = "0.00", inclusive = false, message = "Withdrawal amount must be greater than zero")
    @Digits(integer = 17, fraction = 2, message = "Withdrawal amount must have at most 17 integer digits and 2 decimal places")
    BigDecimal amount,

    @NotNull(message = "Currency is required")
    WalletCurrency currency,

    @NotBlank(message = "Idempotency key is required")
    @Size(max = 100, message = "Idempotency key must be at most 100 characters")
    String idempotencyKey
) {
}
