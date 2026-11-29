package com.example.finflow.modules.transaction.entity;

import com.example.finflow.modules.auth.entity.User;
import com.example.finflow.modules.transaction.enums.TransactionStatus;
import com.example.finflow.modules.transaction.enums.TransactionType;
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

@Entity
@Table(
    name = "transactions",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_transactions_reference", columnNames = "reference"),
        @UniqueConstraint(
            name = "uk_transactions_user_idempotency_key",
            columnNames = {"user_id", "idempotency_key"}
        )
    }
)
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_transactions_user_id")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "wallet_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_transactions_wallet_id")
    )
    private Wallet wallet;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 20)
    private TransactionType transactionType;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private WalletCurrency currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_status", nullable = false, length = 20)
    private TransactionStatus transactionStatus;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "provider_reference", length = 255)
    private String providerReference;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(nullable = false, length = 40)
    private String reference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Transaction() {
    }

    public Transaction(
        User user,
        Wallet wallet,
        TransactionType transactionType,
        BigDecimal amount,
        WalletCurrency currency,
        String idempotencyKey,
        String reference
    ) {
        this.user = user;
        this.wallet = wallet;
        this.transactionType = transactionType;
        this.amount = amount;
        this.currency = currency;
        this.idempotencyKey = idempotencyKey;
        this.reference = reference;
        this.transactionStatus = TransactionStatus.PENDING;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void markProcessing() {
        transactionStatus = TransactionStatus.PROCESSING;
    }

    public void complete(String providerReference) {
        transactionStatus = TransactionStatus.COMPLETED;
        this.providerReference = providerReference;
    }

    //records the provider reference while a transaction is still processing or has failed
    public void recordProviderReference(String providerReference) {
        this.providerReference = providerReference;
    }

    public void fail(String failureReason) {
        transactionStatus = TransactionStatus.FAILED;
        this.failureReason = failureReason;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Wallet getWallet() {
        return wallet;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public WalletCurrency getCurrency() {
        return currency;
    }

    public TransactionStatus getTransactionStatus() {
        return transactionStatus;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getProviderReference() {
        return providerReference;
    }

    public String getFailureReason() {
        return failureReason;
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
