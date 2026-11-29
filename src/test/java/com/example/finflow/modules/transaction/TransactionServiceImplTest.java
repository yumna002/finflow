package com.example.finflow.modules.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.enums.RoleEnum;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.payment.provider.PaymentProvider;
import com.example.finflow.modules.payment.provider.PaymentResult;
import com.example.finflow.modules.payment.provider.PaymentStatus;
import com.example.finflow.modules.transaction.dto.request.DepositRequest;
import com.example.finflow.modules.transaction.dto.request.WithdrawalRequest;
import com.example.finflow.modules.transaction.entity.Transaction;
import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
import com.example.finflow.modules.transaction.mapper.TransactionMapper;
import com.example.finflow.modules.transaction.repository.TransactionRepository;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.mockito.InOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

class TransactionServiceImplTest {

    private final WalletRepository walletRepository = mock(WalletRepository.class);
    private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
    private final PaymentProvider paymentProvider = mock(PaymentProvider.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final org.springframework.transaction.TransactionStatus transactionStatus =
        mock(org.springframework.transaction.TransactionStatus.class);
    private final Map<String, Transaction> persistedTransactions = new HashMap<>();
    private final TransactionServiceImpl transactionService = new TransactionServiceImpl(
        walletRepository,
        transactionRepository,
        new TransactionMapper(),
        paymentProvider,
        transactionManager
    );
    private final AuthPrincipal principal = new AuthPrincipal(7L, 3L, "token-id", 0, RoleEnum.USER);

    private User user;
    private Wallet wallet;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, "token")
        );
        user = mock(User.class);
        when(user.getId()).thenReturn(principal.userId());
        wallet = new Wallet(user);
        when(walletRepository.findByUserIdForUpdate(principal.userId())).thenReturn(Optional.of(wallet));
        when(transactionRepository.save(any(Transaction.class)))
            .thenAnswer(invocation -> {
                Transaction transaction = invocation.getArgument(0);
                persistedTransactions.put(transaction.getReference(), transaction);
                return transaction;
            });
        when(transactionRepository.findByReferenceAndUser_Id(anyString(), anyLong()))
            .thenAnswer(invocation ->
                Optional.ofNullable(persistedTransactions.get(invocation.getArgument(0)))
            );
        when(transactionRepository.sumAmountsByWalletIdAndTransactionTypeAndStatuses(
            any(),
            eq(TransactionType.DEPOSIT),
            anyCollection()
        )).thenReturn(BigDecimal.ZERO);
        when(paymentProvider.deposit(any(Transaction.class))).thenReturn(PaymentResult.success("provider-deposit"));
        when(paymentProvider.withdraw(any(Transaction.class))).thenReturn(PaymentResult.success("provider-withdrawal"));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void depositCreditsWalletAndCompletesTransaction() {
        var response = transactionService.deposit(
            new DepositRequest(new BigDecimal("12.50"), WalletCurrency.USD, "deposit-1")
        );

        assertEquals(new BigDecimal("12.50"), wallet.getBalance());
        assertEquals(TransactionStatus.COMPLETED, response.transactionStatus());
        assertEquals("provider-deposit", response.providerReference());
        InOrder order = inOrder(transactionManager, paymentProvider);
        order.verify(transactionManager).commit(any(org.springframework.transaction.TransactionStatus.class));
        order.verify(paymentProvider).deposit(any(Transaction.class));
        order.verify(transactionManager).getTransaction(any(TransactionDefinition.class));
        verify(transactionRepository).flush();
        verify(walletRepository).flush();
    }

    @Test
    void repeatedDepositWithSameIdempotencyKeyDoesNotCreditWalletAgain() {
        Transaction previousTransaction = new Transaction(
            user,
            wallet,
            TransactionType.DEPOSIT,
            new BigDecimal("12.50"),
            WalletCurrency.USD,
            "deposit-1",
            "TXN-existing"
        );
        previousTransaction.complete(null);
        when(transactionRepository.findByUser_IdAndIdempotencyKey(principal.userId(), "deposit-1"))
            .thenReturn(Optional.of(previousTransaction));

        var response = transactionService.deposit(
            new DepositRequest(new BigDecimal("12.50"), WalletCurrency.USD, "deposit-1")
        );

        assertEquals(TransactionStatus.COMPLETED, response.transactionStatus());
        assertEquals(BigDecimal.ZERO, wallet.getBalance());
        verify(transactionRepository, never()).save(any(Transaction.class));
    }

    @Test
    void failedWithdrawalReleasesReservedFundsAndRecordsProviderReason() {
        wallet.deposit(new BigDecimal("12.50"));
        when(paymentProvider.withdraw(any(Transaction.class)))
            .thenReturn(new PaymentResult(
                PaymentStatus.FAILED,
                "provider-failed",
                "Provider declined the withdrawal"
            ));

        var response = transactionService.withdraw(
            new WithdrawalRequest(new BigDecimal("12.50"), WalletCurrency.USD, "withdrawal-1")
        );

        assertEquals(new BigDecimal("12.50"), wallet.getBalance());
        assertEquals(TransactionStatus.FAILED, response.transactionStatus());
        assertEquals("provider-failed", response.providerReference());
        assertEquals("Provider declined the withdrawal", response.failureReason());
    }

    @Test
    void pendingDepositDoesNotCreditWalletAndRemainsProcessing() {
        when(paymentProvider.deposit(any(Transaction.class)))
            .thenReturn(new PaymentResult(
                PaymentStatus.PENDING,
                "provider-pending",
                null
            ));

        var response = transactionService.deposit(
            new DepositRequest(new BigDecimal("12.50"), WalletCurrency.USD, "deposit-pending")
        );

        assertEquals(BigDecimal.ZERO, wallet.getBalance());
        assertEquals(TransactionStatus.PROCESSING, response.transactionStatus());
        assertEquals("provider-pending", response.providerReference());
    }

    @Test
    void successfulWithdrawalKeepsTheReservedDebitAndCompletesTransaction() {
        wallet.deposit(new BigDecimal("20.00"));

        var response = transactionService.withdraw(
            new WithdrawalRequest(new BigDecimal("12.50"), WalletCurrency.USD, "withdrawal-success")
        );

        assertEquals(new BigDecimal("7.50"), wallet.getBalance());
        assertEquals(TransactionStatus.COMPLETED, response.transactionStatus());
        assertEquals("provider-withdrawal", response.providerReference());
    }

    @Test
    void depositRejectsInvalidAmountsBeforeCallingProvider() {
        TransactionException exception = assertThrows(
            TransactionException.class,
            () -> transactionService.deposit(
                new DepositRequest(new BigDecimal("1.001"), WalletCurrency.USD, "deposit-invalid")
            )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
        TransactionException zeroAmountException = assertThrows(
            TransactionException.class,
            () -> transactionService.deposit(
                new DepositRequest(BigDecimal.ZERO, WalletCurrency.USD, "deposit-zero")
            )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, zeroAmountException.getStatus());
        verify(paymentProvider, never()).deposit(any(Transaction.class));
    }

    @Test
    void withdrawalRejectsAmountsAboveAvailableBalance() {
        TransactionException exception = assertThrows(
            TransactionException.class,
            () -> transactionService.withdraw(
                new WithdrawalRequest(new BigDecimal("1.00"), WalletCurrency.USD, "withdrawal-1")
            )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
        assertEquals(BigDecimal.ZERO, wallet.getBalance());
        verify(transactionRepository, never()).save(any(Transaction.class));
    }
}
