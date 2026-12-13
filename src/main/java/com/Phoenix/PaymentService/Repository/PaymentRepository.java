package com.Phoenix.PaymentService.Repository;

import com.Phoenix.PaymentService.Entity.Payment;
import com.Phoenix.PaymentService.Entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByPaymentLinkId(String paymentLinkId);
    Optional<Payment> findFirstByOrderIdAndStatus(String orderId, PaymentStatus status);
}
