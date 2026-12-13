package com.Phoenix.PaymentService.Gateway;

import com.Phoenix.PaymentService.Exception.PaymentGatewayException;
import com.razorpay.PaymentLink;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RazorpayPaymentGateway implements PaymentGateway {

    private final RazorpayClient razorpayClient;
    private final String webhookSecret;

    public RazorpayPaymentGateway(RazorpayClient razorpayClient,
                                  @Value("${razorpay.webhook-secret}") String webhookSecret) {
        this.razorpayClient = razorpayClient;
        this.webhookSecret = webhookSecret;
    }

    @Override
    public CreatedPaymentLink createPaymentLink(PaymentLinkRequest request) {
        JSONObject body = new JSONObject();
        body.put("amount", request.amount());
        body.put("currency", request.currency());
        body.put("accept_partial", false);
        body.put("reference_id", request.referenceId());
        body.put("description", request.description());
        body.put("expire_by", request.expiresAtEpochSeconds());

        JSONObject customer = new JSONObject();
        customer.put("name", request.customerName());
        customer.put("contact", request.customerPhone());
        if (request.customerEmail() != null) {
            customer.put("email", request.customerEmail());
        }
        body.put("customer", customer);

        JSONObject notify = new JSONObject();
        notify.put("sms", true);
        notify.put("email", request.customerEmail() != null);
        body.put("notify", notify);
        body.put("reminder_enable", true);

        try {
            PaymentLink link = razorpayClient.paymentLink.create(body);
            String id = link.get("id");
            String url = link.get("short_url");
            return new CreatedPaymentLink(id, url);
        } catch (RazorpayException e) {
            throw new PaymentGatewayException("Could not create payment link", e);
        }
    }

    @Override
    public boolean isValidWebhookSignature(String payload, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        try {
            return Utils.verifyWebhookSignature(payload, signature, webhookSecret);
        } catch (RazorpayException e) {
            return false;
        }
    }
}
