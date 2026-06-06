package com.cts.payment_service.service;

import com.cts.payment_service.dto.PaymentInitiateRequest;
import com.cts.payment_service.dto.PaymentResponse;
import com.cts.payment_service.dto.PaymentUpdateRequest;


import java.util.List;
import java.util.UUID;


public interface PaymentService {
    PaymentResponse initiatePayment(PaymentInitiateRequest request);
    PaymentResponse getPaymentById(UUID paymentId);
    List<PaymentResponse> updatePaymentStatus(UUID paymentId,PaymentUpdateRequest updateRequest);
    PaymentResponse cancelPayment(UUID paymentId);
    List<PaymentResponse> getPaymentsByOrderId(Long orderId);
    void deletePayment(UUID paymentId);
}
