package com.Phoenix.PaymentService.Service;

import com.Phoenix.PaymentService.DTO.PaymentRequestDTO;
import com.Phoenix.PaymentService.DTO.PaymentResponseDTO;

public interface PaymentService {

    PaymentResponseDTO createPaymentLink(PaymentRequestDTO request);

    void handleWebhook(String payload, String signature);
}
