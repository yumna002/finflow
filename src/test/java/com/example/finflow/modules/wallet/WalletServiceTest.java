package com.example.finflow.modules.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.enums.RoleEnum;
import com.example.finflow.modules.auth.repository.UserRepository;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.wallet.dto.request.DepositRequest;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class WalletServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final WalletRepository walletRepository = mock(WalletRepository.class);
    private final WalletService walletService = new WalletService(userRepository, walletRepository);
    private final AuthPrincipal principal = new AuthPrincipal(7L, 3L, "token-id", 0, RoleEnum.USER);

    private User user;

    @BeforeEach
    void setUp() {
        user = mock(User.class);
        when(user.getId()).thenReturn(principal.userId());
        when(userRepository.findById(principal.userId())).thenReturn(Optional.of(user));
    }

    @Test
    void createWalletStartsWithZeroUsdBalance() {
        when(walletRepository.existsByUser_Id(principal.userId())).thenReturn(false);
        when(walletRepository.save(any(Wallet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = walletService.createWallet(principal);

        assertEquals(BigDecimal.ZERO, response.balance());
        assertEquals(WalletCurrency.USD, response.currency());
    }

    @Test
    void createWalletRejectsUsersWhoAlreadyHaveOne() {
        when(walletRepository.existsByUser_Id(principal.userId())).thenReturn(true);

        WalletException exception = assertThrows(
            WalletException.class,
            () -> walletService.createWallet(principal)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void depositAddsFundsToTheAuthenticatedUsersWallet() {
        Wallet wallet = new Wallet(user);
        when(walletRepository.findByUserIdForUpdate(principal.userId())).thenReturn(Optional.of(wallet));

        var response = walletService.addToWallet(
            principal,
            new DepositRequest(new BigDecimal("12.50"))
        );

        assertEquals(new BigDecimal("12.50"), response.balance());
        verify(walletRepository).flush();
    }

    @Test
    void depositRejectsWhenTheUserHasNoWallet() {
        when(walletRepository.findByUserIdForUpdate(principal.userId())).thenReturn(Optional.empty());

        WalletException exception = assertThrows(
            WalletException.class,
            () -> walletService.addToWallet(
                principal,
                new DepositRequest(new BigDecimal("12.50"))
            )
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
    }

    @Test
    void depositRejectsAmountsThatAreNotPositive() {
        WalletException exception = assertThrows(
            WalletException.class,
            () -> walletService.addToWallet(principal, new DepositRequest(BigDecimal.ZERO))
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }
}
