package com.Phoenix.PaymentService.DTO;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PaymentRequestDTO {

    // Amount in paise (e.g. 10000 = Rs 100.00)
    @Positive
    private long amount;
    @NotBlank
    private String orderId;
    private String description;
    @NotBlank
    private String customerName;
    @NotBlank
    private String customerPhone;
    @Email
    private String customerEmail;
}
