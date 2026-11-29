package com.example.finflow.modules.transaction;

import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.payment.provider.PaymentProvider;
import com.example.finflow.modules.payment.provider.PaymentResult;
import com.example.finflow.modules.transaction.dto.request.DepositRequest;
import com.example.finflow.modules.transaction.dto.request.WithdrawalRequest;
import com.example.finflow.modules.transaction.dto.response.TransactionResponse;
import com.example.finflow.modules.transaction.entity.Transaction;
import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
import com.example.finflow.modules.transaction.mapper.TransactionMapper;
import com.example.finflow.modules.transaction.repository.TransactionRepository;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class TransactionServiceImpl implements TransactionService {

    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionMapper transactionMapper;
    private final PaymentProvider paymentProvider;
    private final TransactionTemplate transactionTemplate;

    //receives the repositories, mapper, provider, and transaction manager used by transaction operations
    public TransactionServiceImpl(
        WalletRepository walletRepository,
        TransactionRepository transactionRepository,
        TransactionMapper transactionMapper,
        PaymentProvider paymentProvider,
        PlatformTransactionManager transactionManager
    ) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.transactionMapper = transactionMapper;
        this.paymentProvider = paymentProvider;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    //prepares a deposit, calls the provider without a database transaction, and settles its result
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TransactionResponse deposit(DepositRequest request) {
        //gets the owner only from the authenticated security principal
        Long userId = getAuthenticatedUserId();

        //commits the pending deposit before any external provider request
        TransactionPreparation preparation = transactionTemplate.execute(status -> prepareDeposit(userId, request));
        if (preparation.existingResponse() != null) {
            return preparation.existingResponse();
        }

        Transaction transaction = preparation.transaction();
        //calls the provider after the preparation transaction has committed
        PaymentResult paymentResult = paymentProvider.deposit(transaction);

        //atomically credits a successful deposit and updates its transaction status
        return transactionTemplate.execute(status ->
            settleDeposit(userId, transaction.getReference(), paymentResult)
        );
    }

    //reserves a withdrawal, calls the provider outside database transactions, and settles its result
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TransactionResponse withdraw(WithdrawalRequest request) {
        //gets the owner only from the authenticated security principal
        Long userId = getAuthenticatedUserId();

        //commits the withdrawal reservation and pending transaction before the provider request
        TransactionPreparation preparation = transactionTemplate.execute(status ->
            prepareWithdrawal(userId, request)
        );
        if (preparation.existingResponse() != null) {
            return preparation.existingResponse();
        }

        Transaction transaction = preparation.transaction();
        //calls the provider after the reservation transaction has committed
        PaymentResult paymentResult = paymentProvider.withdraw(transaction);

        //atomically confirms or releases the reserved withdrawal and updates its status
        return transactionTemplate.execute(status ->
            settleWithdrawal(userId, transaction.getReference(), paymentResult)
        );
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

    //validates a deposit and persists its pending transaction before provider processing
    private TransactionPreparation prepareDeposit(Long userId, DepositRequest request) {
        validateAmount(request.amount(), "Deposit");
        Wallet wallet = findAndValidateWallet(userId, request.currency());

        Transaction existing = transactionRepository
            .findByUser_IdAndIdempotencyKey(userId, request.idempotencyKey())
            .orElse(null);
        if (existing != null) {
            return new TransactionPreparation(
                null,
                returnExistingOrReject(existing, TransactionType.DEPOSIT, request.amount(), request.currency())
            );
        }

        //reserves balance capacity for this pending deposit to protect concurrent deposits
        BigDecimal pendingDeposits = transactionRepository.sumAmountsByWalletIdAndTransactionTypeAndStatuses(
            wallet.getId(),
            TransactionType.DEPOSIT,
            List.of(TransactionStatus.PENDING, TransactionStatus.PROCESSING)
        );
        if (wallet.getBalance().add(pendingDeposits).add(request.amount()).compareTo(MAX_BALANCE) > 0) {
            throw new TransactionException(HttpStatus.UNPROCESSABLE_ENTITY, "Maximum wallet balance exceeded");
        }

        //creates a pending deposit transaction with a unique internal reference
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
        return new TransactionPreparation(transaction, null);
    }

    //validates available funds and commits a pending withdrawal with its amount reserved
    private TransactionPreparation prepareWithdrawal(Long userId, WithdrawalRequest request) {
        validateAmount(request.amount(), "Withdrawal");
        Wallet wallet = findAndValidateWallet(userId, request.currency());

        Transaction existing = transactionRepository
            .findByUser_IdAndIdempotencyKey(userId, request.idempotencyKey())
            .orElse(null);
        if (existing != null) {
            return new TransactionPreparation(
                null,
                returnExistingOrReject(existing, TransactionType.WITHDRAWAL, request.amount(), request.currency())
            );
        }

        //rejects withdrawals that exceed the wallet's available balance
        if (wallet.getBalance().compareTo(request.amount()) < 0) {
            throw new TransactionException(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient wallet balance");
        }

        //reserves the amount and creates its pending transaction atomically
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
        return new TransactionPreparation(transaction, null);
    }

    //applies the provider result and credits the wallet only after deposit success
    private TransactionResponse settleDeposit(Long userId, String reference, PaymentResult paymentResult) {
        Transaction transaction = findTransaction(userId, reference);
        Wallet wallet = findAndValidateWallet(userId, transaction.getCurrency());
        transaction.recordProviderReference(paymentResult.providerReference());

        switch (paymentResult.paymentStatus()) {
            case SUCCESS -> {
                wallet.deposit(transaction.getAmount());
                transaction.complete(paymentResult.providerReference());
            }
            case FAILED -> transaction.fail(paymentResult.failureReason());
            case PENDING -> transaction.markProcessing();
        }
        transactionRepository.flush();
        walletRepository.flush();
        return transactionMapper.toResponse(transaction);
    }

    //confirms a successful withdrawal or restores its reservation after provider failure
    private TransactionResponse settleWithdrawal(Long userId, String reference, PaymentResult paymentResult) {
        Transaction transaction = findTransaction(userId, reference);
        Wallet wallet = findAndValidateWallet(userId, transaction.getCurrency());
        transaction.recordProviderReference(paymentResult.providerReference());

        switch (paymentResult.paymentStatus()) {
            case SUCCESS -> transaction.complete(paymentResult.providerReference());
            case FAILED -> {
                wallet.deposit(transaction.getAmount());
                transaction.fail(paymentResult.failureReason());
            }
            case PENDING -> transaction.markProcessing();
        }
        transactionRepository.flush();
        walletRepository.flush();
        return transactionMapper.toResponse(transaction);
    }

    //loads a transaction owned by the authenticated user for provider-result settlement
    private Transaction findTransaction(Long userId, String reference) {
        return transactionRepository.findByReferenceAndUser_Id(reference, userId)
            .orElseThrow(() -> new TransactionException(HttpStatus.NOT_FOUND, "Transaction not found"));
    }

    //rejects amounts that are absent or not positive
    private void validateAmount(BigDecimal amount, String operation) {
        if (amount == null || amount.signum() <= 0) {
            throw new TransactionException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                operation + " amount must be greater than zero"
            );
        }
        if (amount.scale() > 2 || amount.precision() - amount.scale() > 17) {
            throw new TransactionException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                operation + " amount must have at most 17 integer digits and 2 decimal places"
            );
        }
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

    //holds either a newly persisted transaction or an existing idempotent response
    private record TransactionPreparation(Transaction transaction, TransactionResponse existingResponse) {
    }
}
