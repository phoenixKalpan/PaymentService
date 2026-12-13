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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private PaymentGateway gateway;
    private PaymentRepository repository;
    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        gateway = mock(PaymentGateway.class);
        repository = mock(PaymentRepository.class);
        service = new PaymentServiceImpl(gateway, repository, Clock.fixed(NOW, ZoneOffset.UTC), 30);
        when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createsLinkAndSavesPendingPayment() {
        when(repository.findFirstByOrderIdAndStatus("order-1", PaymentStatus.PENDING)).thenReturn(Optional.empty());
        when(gateway.createPaymentLink(any())).thenReturn(new CreatedPaymentLink("plink_1", "https://rzp.io/l/abc"));

        PaymentResponseDTO response = service.createPaymentLink(request("order-1"));

        assertThat(response.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(response.paymentUrl()).isEqualTo("https://rzp.io/l/abc");

        ArgumentCaptor<PaymentLinkRequest> sent = ArgumentCaptor.forClass(PaymentLinkRequest.class);
        verify(gateway).createPaymentLink(sent.capture());
        assertThat(sent.getValue().referenceId()).isEqualTo("order-1");
        assertThat(sent.getValue().customerName()).isEqualTo("Asha");
        assertThat(sent.getValue().customerPhone()).isEqualTo("9999999999");
        assertThat(sent.getValue().expiresAtEpochSeconds()).isEqualTo(NOW.plusSeconds(30 * 60).getEpochSecond());
    }

    @Test
    void returnsExistingPendingLinkInsteadOfCreatingAnother() {
        Payment existing = payment("plink_1", PaymentStatus.PENDING);
        when(repository.findFirstByOrderIdAndStatus("order-1", PaymentStatus.PENDING)).thenReturn(Optional.of(existing));

        PaymentResponseDTO response = service.createPaymentLink(request("order-1"));

        assertThat(response.paymentUrl()).isEqualTo(existing.getPaymentUrl());
        verify(gateway, never()).createPaymentLink(any());
    }

    @Test
    void rejectsWebhookWithInvalidSignature() {
        when(gateway.isValidWebhookSignature("{}", "bad")).thenReturn(false);

        assertThatThrownBy(() -> service.handleWebhook("{}", "bad"))
                .isInstanceOf(InvalidWebhookSignatureException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsSignedWebhookWithMalformedPayload() {
        when(gateway.isValidWebhookSignature("not-json", "sig")).thenReturn(true);

        assertThatThrownBy(() -> service.handleWebhook("not-json", "sig"))
                .isInstanceOf(InvalidWebhookPayloadException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void paidEventMarksPaymentSuccessful() {
        Payment pending = payment("plink_1", PaymentStatus.PENDING);
        when(gateway.isValidWebhookSignature(any(), any())).thenReturn(true);
        when(repository.findByPaymentLinkId("plink_1")).thenReturn(Optional.of(pending));

        service.handleWebhook(paidEvent("plink_1", "pay_123"), "sig");

        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(pending.getRazorpayPaymentId()).isEqualTo("pay_123");
        verify(repository).save(pending);
    }

    @Test
    void duplicatePaidEventIsIgnored() {
        Payment alreadyPaid = payment("plink_1", PaymentStatus.SUCCESS);
        when(gateway.isValidWebhookSignature(any(), any())).thenReturn(true);
        when(repository.findByPaymentLinkId("plink_1")).thenReturn(Optional.of(alreadyPaid));

        service.handleWebhook(paidEvent("plink_1", "pay_123"), "sig");

        verify(repository, never()).save(any());
    }

    @Test
    void unknownEventTypeIsIgnored() {
        when(gateway.isValidWebhookSignature(any(), any())).thenReturn(true);

        service.handleWebhook("{\"event\":\"refund.created\",\"payload\":{}}", "sig");

        verify(repository, never()).save(any());
    }

    private static PaymentRequestDTO request(String orderId) {
        PaymentRequestDTO dto = new PaymentRequestDTO();
        dto.setOrderId(orderId);
        dto.setAmount(10000);
        dto.setCustomerName("Asha");
        dto.setCustomerPhone("9999999999");
        dto.setCustomerEmail("asha@example.com");
        return dto;
    }

    private static Payment payment(String linkId, PaymentStatus status) {
        Payment p = new Payment();
        p.setOrderId("order-1");
        p.setAmount(10000);
        p.setCurrency("INR");
        p.setStatus(status);
        p.setPaymentLinkId(linkId);
        p.setPaymentUrl("https://rzp.io/l/existing");
        return p;
    }

    private static String paidEvent(String linkId, String paymentId) {
        return "{\"event\":\"payment_link.paid\",\"payload\":{"
                + "\"payment_link\":{\"entity\":{\"id\":\"" + linkId + "\",\"status\":\"paid\"}},"
                + "\"payment\":{\"entity\":{\"id\":\"" + paymentId + "\"}}}}";
    }
}
