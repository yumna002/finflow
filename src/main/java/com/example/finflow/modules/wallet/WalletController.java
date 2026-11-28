package com.example.finflow.modules.wallet;

import com.example.finflow.common.response.ApiResponse;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.wallet.dto.request.DepositRequest;
import com.example.finflow.modules.wallet.dto.response.WalletResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallet")
@SecurityRequirement(name = "bearerAuth")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<WalletResponse>> getMyWallet(
        @AuthenticationPrincipal AuthPrincipal principal
    ) {
        WalletResponse wallet = walletService.getMyWallet(principal);
        return ResponseEntity.ok(
            ApiResponse.success(HttpStatus.OK.value(), "Wallet retrieved", wallet)
        );
    }

    @PostMapping
    public ResponseEntity<ApiResponse<WalletResponse>> createWallet(
        @AuthenticationPrincipal AuthPrincipal principal
    ) {
        WalletResponse wallet = walletService.createWallet(principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(
            ApiResponse.success(HttpStatus.CREATED.value(), "Wallet created", wallet)
        );
    }

    @PostMapping("/deposits")
    public ResponseEntity<ApiResponse<WalletResponse>> addToMyWallet(
        @AuthenticationPrincipal AuthPrincipal principal,
        @Valid @RequestBody DepositRequest request
    ) {
        WalletResponse wallet = walletService.addToWallet(principal, request);
        return ResponseEntity.ok(
            ApiResponse.success(HttpStatus.OK.value(), "Deposit successful", wallet)
        );
    }
}
