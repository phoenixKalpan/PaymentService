package com.Phoenix.PaymentService.DTO;

import com.Phoenix.PaymentService.Entity.PaymentStatus;

import java.util.UUID;

public record PaymentResponseDTO(UUID paymentId, String orderId, PaymentStatus status, String paymentUrl) {
}
