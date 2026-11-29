package com.example.finflow.modules.payment.provider;

import com.example.finflow.modules.transaction.entity.Transaction;

//define the contract implemented by every payment provider
public interface PaymentProvider {

    //process a deposit through the payment provider
    PaymentResult deposit(Transaction transaction);

    //process a withdrawal through the payment provider
    PaymentResult withdraw(Transaction transaction);
}
