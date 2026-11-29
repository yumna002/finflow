package com.example.finflow.modules.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.enums.RoleEnum;
import com.example.finflow.modules.auth.security.AuthPrincipal;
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
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class TransactionServiceImplTest {

    private final WalletRepository walletRepository = mock(WalletRepository.class);
    private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
    private final TransactionServiceImpl transactionService = new TransactionServiceImpl(
        walletRepository,
        transactionRepository,
        new TransactionMapper()
    );
    private final AuthPrincipal principal = new AuthPrincipal(7L, 3L, "token-id", 0, RoleEnum.USER);

    private User user;
    private Wallet wallet;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, "token")
        );
        user = mock(User.class);
        when(user.getId()).thenReturn(principal.userId());
        wallet = new Wallet(user);
        when(walletRepository.findByUserIdForUpdate(principal.userId())).thenReturn(Optional.of(wallet));
        when(transactionRepository.save(any(Transaction.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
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
