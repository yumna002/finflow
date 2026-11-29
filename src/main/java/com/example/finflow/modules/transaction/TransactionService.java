package com.example.finflow.modules.transaction;

import com.example.finflow.modules.transaction.dto.request.DepositRequest;
import com.example.finflow.modules.transaction.dto.request.WithdrawalRequest;
import com.example.finflow.modules.transaction.dto.response.TransactionResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TransactionService {

    TransactionResponse deposit(DepositRequest request);

    TransactionResponse withdraw(WithdrawalRequest request);

    TransactionResponse getTransaction(String reference);

    Page<TransactionResponse> getMyTransactions(Pageable pageable);
}
