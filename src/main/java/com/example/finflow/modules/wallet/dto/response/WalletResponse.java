package com.example.finflow.modules.wallet.dto.response;

import com.example.finflow.modules.wallet.enums.WalletCurrency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;

public record WalletResponse(
    @NotNull @Positive Long id,
    @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal balance,
    @NotNull WalletCurrency currency,
    @NotNull Instant createdAt,
    @NotNull Instant updatedAt
) {
}
