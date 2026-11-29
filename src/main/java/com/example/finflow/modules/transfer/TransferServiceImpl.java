package com.example.finflow.modules.transfer;

import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.transaction.entity.Transaction;
import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
import com.example.finflow.modules.transaction.repository.TransactionRepository;
import com.example.finflow.modules.transfer.dto.request.CreateTransferRequest;
import com.example.finflow.modules.transfer.dto.response.TransferResponse;
import com.example.finflow.modules.transfer.entity.Transfer;
import com.example.finflow.modules.transfer.enums.TransferStatus;
import com.example.finflow.modules.transfer.mapper.TransferMapper;
import com.example.finflow.modules.transfer.repository.TransferRepository;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

//implement atomic transfer operations across wallets and their financial transaction records
@Service
public class TransferServiceImpl implements TransferService {

    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final TransferRepository transferRepository;
    private final TransferMapper transferMapper;

    //receive the repositories and mapper used by transfer operations
    public TransferServiceImpl(
        WalletRepository walletRepository,
        TransactionRepository transactionRepository,
        TransferRepository transferRepository,
        TransferMapper transferMapper
    ) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.transferRepository = transferRepository;
        this.transferMapper = transferMapper;
    }

    //validate participants and amount, lock wallets, then atomically apply and record the transfer
    @Override
    @Transactional
    public TransferResponse createTransfer(CreateTransferRequest request) {
        //identify the sender only from the authenticated security principal
        Long senderUserId = getAuthenticatedUserId();

        //validate the request before loading or changing wallet balances
        validateRequest(request, senderUserId);
        Long receiverUserId = request.receiverUserId();
        BigDecimal amount = request.amount();

        //lock both wallets in a consistent user-id order to prevent races and deadlocks
        TransferWallets wallets = lockParticipantWallets(senderUserId, receiverUserId);
        Wallet senderWallet = wallets.senderWallet();
        Wallet receiverWallet = wallets.receiverWallet();

        //verify that both wallets and the requested transfer use the supported currency
        validateCurrency(request.currency(), senderWallet, receiverWallet);

        //ensure the sender can pay and the receiver balance remains within database precision
        validateBalances(senderWallet, receiverWallet, amount);

        //generate unique references for the transfer and its two financial transaction records
        String transferReference = generateTransferReference();

        //apply both balance changes in the same transaction
        senderWallet.withdraw(amount);
        receiverWallet.deposit(amount);

        //record the sender's outgoing transfer in the financial transaction ledger
        saveFinancialTransaction(senderWallet, TransactionType.TRANSFER_OUT, amount, "TRANSFER-OUT", transferReference);

        //record the receiver's incoming transfer in the financial transaction ledger
        saveFinancialTransaction(receiverWallet, TransactionType.TRANSFER_IN, amount, "TRANSFER-IN", transferReference);

        //persist the completed transfer after both ledger entries are prepared
        Transfer transfer = transferRepository.save(
            new Transfer(
                senderWallet,
                receiverWallet,
                amount,
                request.currency(),
                TransferStatus.COMPLETED,
                transferReference
            )
        );

        //flush all related changes so constraint failures roll back the entire transfer
        transactionRepository.flush();
        transferRepository.flush();
        walletRepository.flush();
        return transferMapper.toResponse(transfer);
    }

    //retrieve transfer details only for one of its authenticated participants
    @Override
    @Transactional(readOnly = true)
    public TransferResponse getTransfer(String reference) {
        //identify the requesting user only from the authenticated principal
        Long userId = getAuthenticatedUserId();

        //load a transfer by reference and report a not-found response when it does not exist
        Transfer transfer = transferRepository.findByReference(reference)
            .orElseThrow(() -> new TransferException(HttpStatus.NOT_FOUND, "Transfer not found"));

        //allow access only to the sender or receiver of this transfer
        if (!transfer.getSenderWallet().getUser().getId().equals(userId)
            && !transfer.getReceiverWallet().getUser().getId().equals(userId)) {
            throw new TransferException(HttpStatus.FORBIDDEN, "You are not allowed to view this transfer");
        }

        //map the authorized transfer to its response DTO
        return transferMapper.toResponse(transfer);
    }

    //retrieve the authenticated user's transfer history with newest-first default sorting
    @Override
    @Transactional(readOnly = true)
    public Page<TransferResponse> getTransferHistory(Pageable pageable) {
        //identify the requesting user only from the authenticated principal
        Long userId = getAuthenticatedUserId();

        //apply newest-first ordering when the caller does not supply a sort
        Pageable effectivePageable = pageable.getSort().isSorted()
            ? pageable
            : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));

        //load transfers involving the user and map each entry to its response DTO
        return transferRepository.findAllInvolvingUser(userId, effectivePageable)
            .map(transferMapper::toResponse);
    }

    //validate required request values and reject self-transfers
    private void validateRequest(CreateTransferRequest request, Long senderUserId) {
        if (request == null) {
            throw new TransferException(HttpStatus.BAD_REQUEST, "Transfer request is required");
        }
        if (request.receiverUserId() == null || request.receiverUserId() <= 0) {
            throw new TransferException(HttpStatus.UNPROCESSABLE_ENTITY, "Receiver user ID must be positive");
        }
        if (senderUserId.equals(request.receiverUserId())) {
            throw new TransferException(HttpStatus.UNPROCESSABLE_ENTITY, "A user cannot transfer money to themselves");
        }
        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0
            || amount.scale() > 2
            || amount.precision() - amount.scale() > 17) {
            throw new TransferException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Transfer amount must be positive and have at most 17 integer digits and 2 decimal places"
            );
        }
        if (request.currency() == null) {
            throw new TransferException(HttpStatus.UNPROCESSABLE_ENTITY, "Transfer currency is required");
        }
    }

    //lock participant wallets in the same order for every transfer between the same two users
    private TransferWallets lockParticipantWallets(Long senderUserId, Long receiverUserId) {
        Long firstUserId = senderUserId < receiverUserId ? senderUserId : receiverUserId;
        Long secondUserId = senderUserId < receiverUserId ? receiverUserId : senderUserId;
        Wallet firstWallet = findWalletForUpdate(firstUserId);
        Wallet secondWallet = findWalletForUpdate(secondUserId);

        return senderUserId.equals(firstUserId)
            ? new TransferWallets(firstWallet, secondWallet)
            : new TransferWallets(secondWallet, firstWallet);
    }

    //load one participant's wallet with a pessimistic write lock
    private Wallet findWalletForUpdate(Long userId) {
        return walletRepository.findByUserIdForUpdate(userId)
            .orElseThrow(() -> new TransferException(HttpStatus.NOT_FOUND, "Wallet not found"));
    }

    //verify the request and both wallets use USD
    private void validateCurrency(WalletCurrency requestedCurrency, Wallet senderWallet, Wallet receiverWallet) {
        if (requestedCurrency != WalletCurrency.USD
            || senderWallet.getCurrency() != WalletCurrency.USD
            || receiverWallet.getCurrency() != WalletCurrency.USD) {
            throw new TransferException(HttpStatus.UNPROCESSABLE_ENTITY, "Only USD transfers are supported");
        }
    }

    //verify sufficient sender funds and that crediting the receiver will not overflow its balance column
    private void validateBalances(Wallet senderWallet, Wallet receiverWallet, BigDecimal amount) {
        if (senderWallet.getBalance().compareTo(amount) < 0) {
            throw new TransferException(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient wallet balance");
        }
        if (receiverWallet.getBalance().add(amount).compareTo(MAX_BALANCE) > 0) {
            throw new TransferException(HttpStatus.UNPROCESSABLE_ENTITY, "Maximum wallet balance exceeded");
        }
    }

    //save one completed outgoing or incoming financial transaction record
    private void saveFinancialTransaction(
        Wallet wallet,
        TransactionType transactionType,
        BigDecimal amount,
        String idempotencyPrefix,
        String transferReference
    ) {
        Transaction transaction = new Transaction(
            wallet.getUser(),
            wallet,
            transactionType,
            amount,
            wallet.getCurrency(),
            idempotencyPrefix + "-" + transferReference,
            generateTransactionReference()
        );
        transaction.complete(null);
        transactionRepository.save(transaction);
    }

    //load the current user's ID without trusting any sender ID in the request
    private Long getAuthenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal principal)) {
            throw new TransferException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return principal.userId();
    }

    //generate an application reference for the transfer
    private String generateTransferReference() {
        return "TRF-" + UUID.randomUUID();
    }

    //generate an application reference for a financial transaction
    private String generateTransactionReference() {
        return "TXN-" + UUID.randomUUID();
    }

    //hold sender and receiver wallets after they have been locked
    private record TransferWallets(Wallet senderWallet, Wallet receiverWallet) {
    }
}
