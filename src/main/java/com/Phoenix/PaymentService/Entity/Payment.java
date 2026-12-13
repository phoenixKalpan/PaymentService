package com.Phoenix.PaymentService.Entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "payments")
@Getter
@Setter
public class Payment extends BaseModel {

    // The order this payment belongs to; also sent to Razorpay as reference_id.
    @Column(nullable = false)
    private String orderId;

    // Amount in the smallest currency unit (paise for INR), as Razorpay expects.
    @Column(nullable = false)
    private long amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    // Razorpay payment link id (plink_...), used to match webhook events.
    @Column(unique = true)
    private String paymentLinkId;

    private String paymentUrl;

    // Razorpay payment id (pay_...), set when the customer pays.
    private String razorpayPaymentId;
}
