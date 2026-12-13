package com.Phoenix.PaymentService.Service;

import com.Phoenix.PaymentService.DTO.PaymentRequestDTO;
import com.Phoenix.PaymentService.DTO.PaymentResponseDTO;
import com.Phoenix.PaymentService.Entity.Payment;
import com.Phoenix.PaymentService.Entity.PaymentStatus;
import com.Phoenix.PaymentService.Exception.InvalidWebhookPayloadException;
import com.Phoenix.PaymentService.Exception.InvalidWebhookSignatureException;
import com.Phoenix.PaymentService.Gateway.PaymentGateway;
import com.Phoenix.PaymentService.Gateway.PaymentGateway.CreatedPaymentLink;
import com.Phoenix.PaymentService.Gateway.PaymentGateway.PaymentLinkRequest;
import com.Phoenix.PaymentService.Repository.PaymentRepository;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

@Service
public class PaymentServiceImpl implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceImpl.class);
    private static final String CURRENCY = "INR";

    private final PaymentGateway paymentGateway;
    private final PaymentRepository paymentRepository;
    private final Clock clock;
    private final Duration linkExpiry;

    public PaymentServiceImpl(PaymentGateway paymentGateway,
                              PaymentRepository paymentRepository,
                              Clock clock,
                              @Value("${razorpay.link-expiry-minutes:30}") long linkExpiryMinutes) {
        this.paymentGateway = paymentGateway;
        this.paymentRepository = paymentRepository;
        this.clock = clock;
        this.linkExpiry = Duration.ofMinutes(linkExpiryMinutes);
    }

    @Override
    @Transactional
    public PaymentResponseDTO createPaymentLink(PaymentRequestDTO request) {
        // Idempotency: if this order already has a pending payment, return the same link
        // instead of creating a second one (e.g. when the client retries).
        Optional<Payment> existing =
                paymentRepository.findFirstByOrderIdAndStatus(request.getOrderId(), PaymentStatus.PENDING);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        String description = request.getDescription() != null
                ? request.getDescription()
                : "Payment for order " + request.getOrderId();
        long expiresAt = clock.instant().plus(linkExpiry).getEpochSecond();

        CreatedPaymentLink link = paymentGateway.createPaymentLink(new PaymentLinkRequest(
                request.getOrderId(), request.getAmount(), CURRENCY, description,
                request.getCustomerName(), request.getCustomerPhone(), request.getCustomerEmail(),
                expiresAt));

        Payment payment = new Payment();
        payment.setOrderId(request.getOrderId());
        payment.setAmount(request.getAmount());
        payment.setCurrency(CURRENCY);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setPaymentLinkId(link.id());
        payment.setPaymentUrl(link.url());
        Payment saved = paymentRepository.save(payment);

        log.info("Created payment link {} for order {}", link.id(), request.getOrderId());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void handleWebhook(String payload, String signature) {
        // Never trust a webhook without verifying it was signed by Razorpay.
        if (!paymentGateway.isValidWebhookSignature(payload, signature)) {
            throw new InvalidWebhookSignatureException();
        }

        // A signed but malformed body is bad input (400), not a server error: a 500 would make Razorpay retry it.
        JSONObject event;
        try {
            event = new JSONObject(payload);
        } catch (JSONException e) {
            throw new InvalidWebhookPayloadException(e);
        }
        String eventType = event.optString("event");
        PaymentStatus newStatus = switch (eventType) {
            case "payment_link.paid" -> PaymentStatus.SUCCESS;
            case "payment_link.expired" -> PaymentStatus.EXPIRED;
            case "payment_link.cancelled" -> PaymentStatus.FAILED;
            default -> null;
        };
        if (newStatus == null) {
            log.info("Ignoring webhook event {}", eventType);
            return;
        }

        JSONObject body = event.optJSONObject("payload");
        JSONObject linkEntity = entityOf(body, "payment_link");
        if (linkEntity == null) {
            log.warn("Webhook {} has no payment_link entity", eventType);
            return;
        }
        String linkId = linkEntity.optString("id");

        Optional<Payment> found = paymentRepository.findByPaymentLinkId(linkId);
        if (found.isEmpty()) {
            log.warn("Webhook {} for unknown payment link {}", eventType, linkId);
            return;
        }

        Payment payment = found.get();
        // Idempotency: Razorpay may deliver the same event more than once.
        // Only a PENDING payment can move to a final state.
        if (payment.getStatus() != PaymentStatus.PENDING) {
            log.info("Payment {} already {}, ignoring duplicate {}", payment.getId(), payment.getStatus(), eventType);
            return;
        }

        payment.setStatus(newStatus);
        JSONObject paymentEntity = entityOf(body, "payment");
        if (paymentEntity != null) {
            payment.setRazorpayPaymentId(paymentEntity.optString("id", null));
        }
        paymentRepository.save(payment);
        log.info("Payment {} for order {} is now {}", payment.getId(), payment.getOrderId(), newStatus);
    }

    private static JSONObject entityOf(JSONObject body, String key) {
        if (body == null) {
            return null;
        }
        JSONObject wrapper = body.optJSONObject(key);
        return wrapper == null ? null : wrapper.optJSONObject("entity");
    }

    private static PaymentResponseDTO toResponse(Payment payment) {
        return new PaymentResponseDTO(payment.getId(), payment.getOrderId(), payment.getStatus(), payment.getPaymentUrl());
    }
}
