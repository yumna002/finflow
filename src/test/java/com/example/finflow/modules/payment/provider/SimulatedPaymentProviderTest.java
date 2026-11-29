package com.example.finflow.modules.payment.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.example.finflow.modules.transaction.entity.Transaction;
import org.junit.jupiter.api.Test;

class SimulatedPaymentProviderTest {

    private final SimulatedPaymentProvider paymentProvider = new SimulatedPaymentProvider();
    private final Transaction transaction = mock(Transaction.class);

    @Test
    void depositAndWithdrawalSucceedWithUniqueProviderReferences() {
        PaymentResult depositResult = paymentProvider.deposit(transaction);
        PaymentResult withdrawalResult = paymentProvider.withdraw(transaction);

        assertEquals(PaymentStatus.SUCCESS, depositResult.paymentStatus());
        assertEquals(PaymentStatus.SUCCESS, withdrawalResult.paymentStatus());
        assertTrue(depositResult.providerReference().startsWith("SIM-"));
        assertTrue(withdrawalResult.providerReference().startsWith("SIM-"));
        assertNotEquals(depositResult.providerReference(), withdrawalResult.providerReference());
    }
}
