package com.example.finflow.modules.payment.provider;

import com.example.finflow.modules.transaction.entity.Transaction;
import java.util.UUID;
import org.springframework.stereotype.Component;

//simulate an external payment provider
@Component
public class SimulatedPaymentProvider implements PaymentProvider {

    //simulate deposit processing
    @Override
    public PaymentResult deposit(Transaction transaction) {
        return PaymentResult.success(generateProviderReference());
    }

    //simulate withdrawal processing
    @Override
    public PaymentResult withdraw(Transaction transaction) {
        return PaymentResult.success(generateProviderReference());
    }

    //generate a unique simulated provider reference
    private String generateProviderReference() {
        return "SIM-" + UUID.randomUUID();
    }
}
