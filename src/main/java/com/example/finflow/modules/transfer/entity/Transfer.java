package com.example.finflow.modules.transfer.entity;

import com.example.finflow.modules.transfer.enums.TransferStatus;
import com.example.finflow.modules.wallet.entity.Wallet;
import com.example.finflow.modules.wallet.enums.WalletCurrency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;

//represent an atomic transfer between two wallets
@Entity
@Table(
    name = "transfers",
    uniqueConstraints = @UniqueConstraint(name = "uk_transfers_reference", columnNames = "reference")
)
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "sender_wallet_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_transfers_sender_wallet_id")
    )
    private Wallet senderWallet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "receiver_wallet_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_transfers_receiver_wallet_id")
    )
    private Wallet receiverWallet;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private WalletCurrency currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_status", nullable = false, length = 20)
    private TransferStatus transferStatus;

    @Column(nullable = false, length = 40)
    private String reference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Transfer() {
    }

    //create a transfer with its participants, amount, currency, status, and reference
    public Transfer(
        Wallet senderWallet,
        Wallet receiverWallet,
        BigDecimal amount,
        WalletCurrency currency,
        TransferStatus transferStatus,
        String reference
    ) {
        this.senderWallet = senderWallet;
        this.receiverWallet = receiverWallet;
        this.amount = amount;
        this.currency = currency;
        this.transferStatus = transferStatus;
        this.reference = reference;
    }

    //initialize timestamps when the transfer is first persisted
    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    //refresh the update timestamp when the transfer changes
    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Wallet getSenderWallet() {
        return senderWallet;
    }

    public Wallet getReceiverWallet() {
        return receiverWallet;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public WalletCurrency getCurrency() {
        return currency;
    }

    public TransferStatus getTransferStatus() {
        return transferStatus;
    }

    public String getReference() {
        return reference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
