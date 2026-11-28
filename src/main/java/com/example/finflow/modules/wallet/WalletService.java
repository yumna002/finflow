package com.example.finflow.modules.wallet;

import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.repository.UserRepository;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.wallet.dto.request.DepositRequest;
import com.example.finflow.modules.wallet.dto.response.WalletResponse;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {

    //stores the largest balance supported by the wallet's database precision
    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;

    //receives the repositories used to load owners and persist wallets
    public WalletService(UserRepository userRepository, WalletRepository walletRepository) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
    }

    //creates a zero-balance USD wallet for the authenticated user
    @Transactional
    public WalletResponse createWallet(AuthPrincipal principal) {
        //loads the owner from the authenticated principal
        User user = findUser(principal.userId());

        //rejects duplicate wallets while the database unique constraint handles concurrent requests
        if (walletRepository.existsByUser_Id(user.getId())) {
            throw new WalletException(HttpStatus.CONFLICT, "User already has a wallet");
        }

        //creates and saves a wallet with its owner and default values
        return toResponse(walletRepository.save(new Wallet(user)));
    }

    //validates and applies a deposit to the authenticated user's wallet
    @Transactional
    public WalletResponse addToWallet(AuthPrincipal principal, DepositRequest request) {
        //rejects missing, non-positive, or unsupported-precision deposit amounts
        BigDecimal amount = request == null ? null : request.amount();
        if (amount == null
            || amount.signum() <= 0
            || amount.stripTrailingZeros().scale() > 2
            || amount.precision() - amount.scale() > 17) {
            throw new WalletException(
                HttpStatus.BAD_REQUEST,
                "Deposit amount must be positive and have at most 17 integer digits and 2 decimal places"
            );
        }

        //locks the owner's wallet so simultaneous deposits cannot overwrite each other
        Wallet wallet = walletRepository.findByUserIdForUpdate(principal.userId())
            .orElseThrow(() -> new WalletException(HttpStatus.NOT_FOUND, "Wallet not found"));

        //prevents the resulting balance from exceeding the database column's supported range
        if (wallet.getBalance().add(amount).compareTo(MAX_BALANCE) > 0) {
            throw new WalletException(HttpStatus.UNPROCESSABLE_ENTITY, "Maximum wallet balance exceeded");
        }

        //updates and flushes the wallet before building the response with its new timestamp
        wallet.deposit(amount);
        walletRepository.flush();
        return toResponse(wallet);
    }

    //returns the authenticated user's wallet or reports that it does not exist
    @Transactional(readOnly = true)
    public WalletResponse getMyWallet(AuthPrincipal principal) {
        //looks up a wallet only by the authenticated user's identifier
        Wallet wallet = walletRepository.findByUser_Id(principal.userId())
            .orElseThrow(() -> new WalletException(HttpStatus.NOT_FOUND, "Wallet not found"));
        return toResponse(wallet);
    }

    //loads the user who will own the new wallet
    private User findUser(Long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new WalletException(HttpStatus.NOT_FOUND, "User not found"));
    }

    //maps the wallet entity to the API response DTO
    private WalletResponse toResponse(Wallet wallet) {
        return new WalletResponse(
            wallet.getId(),
            wallet.getBalance(),
            wallet.getCurrency(),
            wallet.getCreatedAt(),
            wallet.getUpdatedAt()
        );
    }
}
