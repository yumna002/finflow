package com.example.finflow.modules.payment.provider;

//represent the result returned by a payment provider
public record PaymentResult(
    PaymentStatus paymentStatus,
    String providerReference,
    String failureReason
) {

    //create a successful payment result
    public static PaymentResult success(String providerReference) {
        return new PaymentResult(PaymentStatus.SUCCESS, providerReference, null);
    }
}
