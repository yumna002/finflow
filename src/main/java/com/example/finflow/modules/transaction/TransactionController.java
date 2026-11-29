package com.example.finflow.modules.transaction;

import com.example.finflow.common.response.ApiResponse;
import com.example.finflow.modules.transaction.dto.request.DepositRequest;
import com.example.finflow.modules.transaction.dto.request.WithdrawalRequest;
import com.example.finflow.modules.transaction.dto.response.TransactionResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@SecurityRequirement(name = "bearerAuth")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping("/deposits")
    public ResponseEntity<ApiResponse<TransactionResponse>> deposit(
        @Valid @RequestBody DepositRequest request
    ) {
        TransactionResponse transaction = transactionService.deposit(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(
            ApiResponse.success(HttpStatus.CREATED.value(), "Deposit transaction created", transaction)
        );
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<ApiResponse<TransactionResponse>> withdraw(
        @Valid @RequestBody WithdrawalRequest request
    ) {
        TransactionResponse transaction = transactionService.withdraw(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(
            ApiResponse.success(HttpStatus.CREATED.value(), "Withdrawal transaction created", transaction)
        );
    }

    @GetMapping("/{reference}")
    public ResponseEntity<ApiResponse<TransactionResponse>> getTransaction(
        @PathVariable String reference
    ) {
        TransactionResponse transaction = transactionService.getTransaction(reference);
        return ResponseEntity.ok(
            ApiResponse.success(HttpStatus.OK.value(), "Transaction retrieved", transaction)
        );
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<TransactionResponse>>> getMyTransactions(Pageable pageable) {
        Page<TransactionResponse> transactions = transactionService.getMyTransactions(pageable);
        return ResponseEntity.ok(
            ApiResponse.success(HttpStatus.OK.value(), "Transactions retrieved", transactions)
        );
    }
}
