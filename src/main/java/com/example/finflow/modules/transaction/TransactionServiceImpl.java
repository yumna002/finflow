package com.example.finflow.modules.transaction;

import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.payment.provider.PaymentProvider;
import com.example.finflow.modules.payment.provider.PaymentResult;
import com.example.finflow.modules.payment.provider.PaymentStatus;
import com.example.finflow.modules.transaction.dto.request.DepositRequest;
import com.example.finflow.modules.transaction.dto.request.WithdrawalRequest;
import com.example.finflow.modules.transaction.dto.response.TransactionResponse;
import com.example.finflow.modules.transaction.entity.Transaction;
import com.example.finflow.modules.transaction.enums.TransactionType;
import com.example.finflow.modules.transaction.mapper.TransactionMapper;
import com.example.finflow.modules.transaction.repository.TransactionRepository;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionServiceImpl implements TransactionService {

    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionMapper transactionMapper;
    private final PaymentProvider paymentProvider;

    //receives the repositories, mapper, and provider used by transaction operations
    public TransactionServiceImpl(
        WalletRepository walletRepository,
        TransactionRepository transactionRepository,
        TransactionMapper transactionMapper,
        PaymentProvider paymentProvider
    ) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.transactionMapper = transactionMapper;
        this.paymentProvider = paymentProvider;
    }

    //validates, processes, and credits a deposit in the same database transaction
    @Override
    @Transactional
    public TransactionResponse deposit(DepositRequest request) {
        //gets the owner only from the authenticated security principal
        Long userId = getAuthenticatedUserId();

        //locks the owner's wallet and rejects missing wallets or unsupported currencies
        Wallet wallet = findAndValidateWallet(userId, request.currency());

        //returns the original result for a retry and rejects reuse for different transaction details
        Transaction existing = transactionRepository
            .findByUser_IdAndIdempotencyKey(userId, request.idempotencyKey())
            .orElse(null);
        if (existing != null) {
            return returnExistingOrReject(existing, TransactionType.DEPOSIT, request.amount(), request.currency());
        }

        //prevents a deposit from exceeding the wallet's supported balance
        if (wallet.getBalance().add(request.amount()).compareTo(MAX_BALANCE) > 0) {
            throw new TransactionException(HttpStatus.UNPROCESSABLE_ENTITY, "Maximum wallet balance exceeded");
        }

        //creates a pending transaction with a unique internal reference
        Transaction transaction = transactionRepository.save(
            new Transaction(
                wallet.getUser(),
                wallet,
                TransactionType.DEPOSIT,
                request.amount(),
                request.currency(),
                request.idempotencyKey(),
                generateReference()
            )
        );

        //marks processing and sends the deposit to the configured provider
        transaction.markProcessing();
        PaymentResult paymentResult = paymentProvider.deposit(transaction);
        transaction.recordProviderReference(paymentResult.providerReference());

        //updates the wallet and transaction according to the provider result
        switch (paymentResult.paymentStatus()) {
            case SUCCESS -> {
                wallet.deposit(request.amount());
                transaction.complete(paymentResult.providerReference());
            }
            case FAILED -> transaction.fail(paymentResult.failureReason());
            case PENDING -> {
                //keeps the transaction processing until the provider confirms its outcome
            }
        }

        //flushes changes before creating the transaction response
        transactionRepository.flush();
        walletRepository.flush();
        return transactionMapper.toResponse(transaction);
    }

    //reserves funds and processes a withdrawal atomically
    @Override
    @Transactional
    public TransactionResponse withdraw(WithdrawalRequest request) {
        //gets the owner only from the authenticated security principal
        Long userId = getAuthenticatedUserId();

        //locks the owner's wallet and rejects missing wallets or unsupported currencies
        Wallet wallet = findAndValidateWallet(userId, request.currency());

        //returns the original result for a retry and rejects reuse for different transaction details
        Transaction existing = transactionRepository
            .findByUser_IdAndIdempotencyKey(userId, request.idempotencyKey())
            .orElse(null);
        if (existing != null) {
            return returnExistingOrReject(existing, TransactionType.WITHDRAWAL, request.amount(), request.currency());
        }

        //rejects withdrawals that exceed the wallet's available balance
        if (wallet.getBalance().compareTo(request.amount()) < 0) {
            throw new TransactionException(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient wallet balance");
        }

        //reserves the withdrawal amount and creates its pending transaction atomically
        wallet.withdraw(request.amount());
        Transaction transaction = transactionRepository.save(
            new Transaction(
                wallet.getUser(),
                wallet,
                TransactionType.WITHDRAWAL,
                request.amount(),
                request.currency(),
                request.idempotencyKey(),
                generateReference()
            )
        );

        //marks processing and sends the withdrawal to the configured provider
        transaction.markProcessing();
        PaymentResult paymentResult = paymentProvider.withdraw(transaction);
        transaction.recordProviderReference(paymentResult.providerReference());

        //keeps or releases reserved funds according to the provider result
        switch (paymentResult.paymentStatus()) {
            case SUCCESS -> transaction.complete(paymentResult.providerReference());
            case FAILED -> {
                wallet.deposit(request.amount());
                transaction.fail(paymentResult.failureReason());
            }
            case PENDING -> {
                //keeps the withdrawal funds reserved until the provider confirms its outcome
            }
        }

        //flushes changes before creating the transaction response
        transactionRepository.flush();
        walletRepository.flush();
        return transactionMapper.toResponse(transaction);
    }

    //returns a transaction only when it belongs to the authenticated user
    @Override
    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(String reference) {
        //gets the owner only from the authenticated security principal
        Long userId = getAuthenticatedUserId();

        //queries by both reference and owner to avoid exposing another user's transaction
        Transaction transaction = transactionRepository.findByReferenceAndUser_Id(reference, userId)
            .orElseThrow(() -> new TransactionException(HttpStatus.NOT_FOUND, "Transaction not found"));
        return transactionMapper.toResponse(transaction);
    }

    //returns a paginated transaction list scoped to the authenticated user
    @Override
    @Transactional(readOnly = true)
    public Page<TransactionResponse> getMyTransactions(Pageable pageable) {
        //gets the owner only from the authenticated security principal
        Long userId = getAuthenticatedUserId();

        //loads and maps only the authenticated user's transactions
        return transactionRepository.findAllByUser_Id(userId, pageable).map(transactionMapper::toResponse);
    }

    //loads the authenticated user's wallet under a write lock and verifies its currency
    private Wallet findAndValidateWallet(Long userId, WalletCurrency currency) {
        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
            .orElseThrow(() -> new TransactionException(HttpStatus.NOT_FOUND, "Wallet not found"));
        if (wallet.getCurrency() != currency) {
            throw new TransactionException(HttpStatus.UNPROCESSABLE_ENTITY, "Transaction currency does not match wallet currency");
        }
        return wallet;
    }

    //returns a previous idempotent result only when its original request matches
    private TransactionResponse returnExistingOrReject(
        Transaction existing,
        TransactionType requestedType,
        BigDecimal requestedAmount,
        WalletCurrency requestedCurrency
    ) {
        if (existing.getTransactionType() != requestedType
            || existing.getAmount().compareTo(requestedAmount) != 0
            || existing.getCurrency() != requestedCurrency) {
            throw new TransactionException(
                HttpStatus.CONFLICT,
                "Idempotency key has already been used for a different transaction"
            );
        }
        return transactionMapper.toResponse(existing);
    }

    //creates a unique internal transaction reference
    private String generateReference() {
        return "TXN-" + UUID.randomUUID();
    }

    //gets the current user's identifier without accepting identity from the request
    private Long getAuthenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal principal)) {
            throw new TransactionException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return principal.userId();
    }
}
