package com.cts.payment_service.controller;


import com.cts.payment_service.dto.PaymentInitiateRequest;
import com.cts.payment_service.dto.PaymentResponse;
import com.cts.payment_service.dto.PaymentUpdateRequest;
import com.cts.payment_service.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(name="Payments" , description = "Payment Service and its endpoints")
@Validated
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @Operation(summary = "Create a new Payment" , description = "payment creation by initiating a request from frontend client")
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody PaymentInitiateRequest request) {
        PaymentResponse response = paymentService.initiatePayment(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "To fetch the payment by their unique id ")
    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> getPaymentById(
            @PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.getPaymentById(paymentId));
    }



    @Operation(summary = "To fetch the payment by their order Id from Order Service")
    @GetMapping("/order/{orderId}")
    public ResponseEntity<List<PaymentResponse>> getPaymentsByOrderId(
            @PathVariable Long orderId) {
        return ResponseEntity.ok(paymentService.getPaymentsByOrderId(orderId));
    }


    @Operation(summary = "Updating the Payment Status")
    @PutMapping("/{paymentId}/status")
    public ResponseEntity<List<PaymentResponse>> updateStatus(
            @PathVariable UUID paymentId,
            @Valid @RequestBody PaymentUpdateRequest request) {
        return ResponseEntity.ok(paymentService.updatePaymentStatus(paymentId, request));
    }

    @Operation(summary = "Cancelling the payment from pending state")
    @PatchMapping("/{paymentId}/cancel")
    public ResponseEntity<PaymentResponse> cancelPayment(
            @PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.cancelPayment(paymentId));
    }

    @Operation(summary = "deleting a payment with their id ")
    @DeleteMapping("/{paymentId}")
    public ResponseEntity<Void> deletePayment(@PathVariable UUID paymentId) {
        paymentService.deletePayment(paymentId);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------------------------
    // Retry endpoint
    // Called when a payment is stuck in PENDING (e.g. provider was down earlier).
    // It re-attempts initiatePayment using the same original request data.
    //
    // Flow:
    //   1. Fetch the existing PENDING payment by ID
    //   2. Reconstruct the PaymentInitiateRequest from it
    //   3. Call initiatePayment() again — which already has @Retry + @CircuitBreaker on it
    //   4. Return 200 if retried successfully, 409 if the payment is not in a retryable state
    @Operation(summary = "retry endpoint for re-initiate payment")
    @PostMapping("/{paymentId}/retry")
    public ResponseEntity<PaymentResponse> retryPayment(
            @PathVariable UUID paymentId) {


        PaymentResponse existing = paymentService.getPaymentById(paymentId);

        if (existing.getPaymentStatus() != com.cts.payment_service.model.PaymentStatus.PENDING) {
            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(PaymentResponse.builder()
                            .paymentId(paymentId)
                            .paymentStatus(existing.getPaymentStatus())
                            .message("Only PENDING payments can be retried. Current status: "
                                    + existing.getPaymentStatus())
                            .build());
        }


        PaymentInitiateRequest retryRequest = new PaymentInitiateRequest();
        retryRequest.setOrderId(existing.getOrderId());
        retryRequest.setAmount(existing.getAmount());
        retryRequest.setPaymentMethod(existing.getPaymentMethod());

        //re-attempt — @Retry and @CircuitBreaker on initiatePayment handle resilience
        PaymentResponse response = paymentService.initiatePayment(retryRequest);
        return ResponseEntity.ok(response);
    }
}