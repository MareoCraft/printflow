package com.printflow.payment;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Reference HMAC-SHA256 gateway provider for development and automated testing.
 * Real production gateways (Razorpay/Stripe) implement the same PaymentProvider interface.
 */
@Component
public class HmacGatewayPaymentProvider implements PaymentProvider {

    @Override
    public String providerCode() {
        return "SANDBOX_HMAC";
    }

    @Override
    public ProviderOrder createOrder(String keyId, String secret, String reference, BigDecimal amount, String currency) {
        return new ProviderOrder("ord_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16), "CREATED");
    }

    @Override
    public boolean verifySignature(String secret, String orderId, String paymentId, String signature) {
        if (secret == null || secret.isBlank() || signature == null || signature.isBlank()) {
            return false;
        }
        String expected = computeHmac(secret, orderId + "|" + paymentId);
        return expected.equalsIgnoreCase(signature.trim());
    }

    public static String computeHmac(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC calculation failed", ex);
        }
    }
}
