package com.Phoenix.PaymentService.Gateway;

/**
 * Abstraction over the payment provider, so the service logic does not depend on Razorpay directly
 * and can be unit-tested (or switched to another provider) without changing PaymentServiceImpl.
 */
public interface PaymentGateway {

    CreatedPaymentLink createPaymentLink(PaymentLinkRequest request);

    boolean isValidWebhookSignature(String payload, String signature);

    record PaymentLinkRequest(String referenceId, long amount, String currency, String description,
                              String customerName, String customerPhone, String customerEmail,
                              long expiresAtEpochSeconds) {
    }

    record CreatedPaymentLink(String id, String url) {
    }
}
