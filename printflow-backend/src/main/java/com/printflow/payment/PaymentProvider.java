package com.printflow.payment;

import java.math.BigDecimal;

/**
 * Provider-agnostic interface so Razorpay, Stripe, PhonePe, or other gateways can be plugged in cleanly.
 */
public interface PaymentProvider {
    String providerCode();
    ProviderOrder createOrder(String keyId, String secret, String reference, BigDecimal amount, String currency);
    boolean verifySignature(String secret, String orderId, String paymentId, String signature);

    record ProviderOrder(String orderId, String status) {}
}
