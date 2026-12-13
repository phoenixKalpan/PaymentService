package com.Phoenix.PaymentService.Exception;

public class InvalidWebhookPayloadException extends RuntimeException {
    public InvalidWebhookPayloadException(Throwable cause) {
        super("Webhook payload is not valid JSON", cause);
    }
}
