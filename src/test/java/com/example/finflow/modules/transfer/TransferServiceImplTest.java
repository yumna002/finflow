package com.example.finflow.modules.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.auth.enums.RoleEnum;
import com.example.finflow.modules.auth.repository.UserRepository;
import com.example.finflow.modules.auth.security.AuthPrincipal;
import com.example.finflow.modules.transaction.entity.Transaction;
import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
import com.example.finflow.modules.transaction.repository.TransactionRepository;
import com.example.finflow.modules.transfer.dto.request.CreateTransferRequest;
import com.example.finflow.modules.transfer.entity.Transfer;
import com.example.finflow.modules.transfer.enums.TransferStatus;
import com.example.finflow.modules.transfer.repository.TransferRepository;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import com.example.finflow.modules.wallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:finflow-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class TransferServiceImplTest {

    @Autowired
    private TransferService transferService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @MockitoSpyBean
    private TransferRepository transferRepository;

    private User sender;
    private User receiver;
    private Wallet senderWallet;
    private Wallet receiverWallet;

    @BeforeEach
    void setUp() {
        String uniqueSuffix = UUID.randomUUID().toString();
        sender = userRepository.saveAndFlush(
            new User("sender-" + uniqueSuffix, "password", RoleEnum.USER)
        );
        receiver = userRepository.saveAndFlush(
            new User("receiver-" + uniqueSuffix, "password", RoleEnum.USER)
        );

        senderWallet = new Wallet(sender);
        senderWallet.deposit(new BigDecimal("100.00"));
        senderWallet = walletRepository.saveAndFlush(senderWallet);

        receiverWallet = walletRepository.saveAndFlush(new Wallet(receiver));

        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new AuthPrincipal(sender.getId(), 1L, "transfer-test", 0, RoleEnum.USER),
                "token"
            )
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void transferUpdatesBothWalletsAndCreatesBothLedgerEntriesAtomically() {
        var response = transferService.createTransfer(
            new CreateTransferRequest(receiver.getId(), new BigDecimal("25.50"), WalletCurrency.USD)
        );

        assertEquals(TransferStatus.COMPLETED, response.transferStatus());
        assertEquals(sender.getId(), response.senderUserId());
        assertEquals(receiver.getId(), response.receiverUserId());
        assertEquals(new BigDecimal("74.50"), walletRepository.findById(senderWallet.getId()).orElseThrow().getBalance());
        assertEquals(new BigDecimal("25.50"), walletRepository.findById(receiverWallet.getId()).orElseThrow().getBalance());

        Transfer storedTransfer = transferRepository.findByReference(response.reference()).orElseThrow();
        assertEquals(TransferStatus.COMPLETED, storedTransfer.getTransferStatus());
        assertEquals(response.reference(), transferService.getTransfer(response.reference()).reference());
        assertEquals(
            1,
            transferService.getTransferHistory(PageRequest.of(0, 10)).getTotalElements()
        );

        var senderTransactions = transactionRepository.findAllByUser_Id(
            sender.getId(),
            PageRequest.of(0, 10)
        ).getContent();
        var receiverTransactions = transactionRepository.findAllByUser_Id(
            receiver.getId(),
            PageRequest.of(0, 10)
        ).getContent();
        assertEquals(1, senderTransactions.size());
        assertEquals(TransactionType.TRANSFER_OUT, senderTransactions.getFirst().getTransactionType());
        assertEquals(TransactionStatus.COMPLETED, senderTransactions.getFirst().getTransactionStatus());
        assertEquals(1, receiverTransactions.size());
        assertEquals(TransactionType.TRANSFER_IN, receiverTransactions.getFirst().getTransactionType());
        assertEquals(TransactionStatus.COMPLETED, receiverTransactions.getFirst().getTransactionStatus());
    }

    @Test
    void transferFailureRollsBackWalletChangesAndLedgerEntries() {
        doThrow(new IllegalStateException("Simulated transfer record persistence failure"))
            .when(transferRepository)
            .save(any(Transfer.class));

        assertThrows(
            IllegalStateException.class,
            () -> transferService.createTransfer(
                new CreateTransferRequest(receiver.getId(), new BigDecimal("25.50"), WalletCurrency.USD)
            )
        );

        assertEquals(new BigDecimal("100.00"), walletRepository.findById(senderWallet.getId()).orElseThrow().getBalance());
        assertEquals(new BigDecimal("0.00"), walletRepository.findById(receiverWallet.getId()).orElseThrow().getBalance());
        assertTrue(transactionRepository.findAllByUser_Id(sender.getId(), PageRequest.of(0, 10)).isEmpty());
        assertTrue(transactionRepository.findAllByUser_Id(receiver.getId(), PageRequest.of(0, 10)).isEmpty());
        assertTrue(transferRepository.findAllInvolvingUser(sender.getId(), PageRequest.of(0, 10)).isEmpty());
    }

    @Test
    void transferRejectsInsufficientBalanceWithoutPersistingRecords() {
        TransferException exception = assertThrows(
            TransferException.class,
            () -> transferService.createTransfer(
                new CreateTransferRequest(receiver.getId(), new BigDecimal("100.01"), WalletCurrency.USD)
            )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
        assertEquals(new BigDecimal("100.00"), walletRepository.findById(senderWallet.getId()).orElseThrow().getBalance());
        assertTrue(transactionRepository.findAllByUser_Id(sender.getId(), PageRequest.of(0, 10)).isEmpty());
        assertTrue(transferRepository.findAllInvolvingUser(sender.getId(), PageRequest.of(0, 10)).isEmpty());
    }
}
