package com.cts.payment_service.service.impl;

import com.cts.payment_service.client.OrderClient;
import com.cts.payment_service.dto.OrderResponse;
import com.cts.payment_service.dto.PaymentInitiateRequest;
import com.cts.payment_service.dto.PaymentResponse;
import com.cts.payment_service.dto.PaymentUpdateRequest;
import com.cts.payment_service.exception.InvalidPaymentRequestException;
import com.cts.payment_service.exception.PaymentNotFoundException;
import com.cts.payment_service.model.Payment;
import com.cts.payment_service.model.PaymentStatus;
import com.cts.payment_service.repository.PaymentRepository;
import com.cts.payment_service.service.PaymentService;
import com.cts.payment_service.service.StripeService;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final OrderClient orderClient;
    private final StripeService stripeService;

    // ─── Initiate Payment ─────────────────────────────────────────────────────
    //
    // Design decisions:
    // 1. @Retry is intentionally REMOVED — initiatePayment has a DB write side
    //    effect (saveAndFlush). Retrying would create duplicate payment records.
    //    @Retry is only safe on pure reads with no side effects.
    //
    // 2. Idempotency check runs FIRST — if a PENDING payment already exists for
    //    this orderId, return it instead of creating a duplicate. This handles
    //    client retries after 503 circuit breaker fallback responses.
    //
    // 3. @CircuitBreaker protects against Order Service being unavailable.
    //    If Order Service is down, fallback returns a graceful PENDING response.
    //
    // 4. FeignException.NotFound (404) is caught explicitly INSIDE the method
    //    and converted to InvalidPaymentRequestException — a business error.
    //    This exception is listed in ignore-exceptions in application.yml so
    //    the circuit breaker does NOT count it as a system failure.

    @Override
    @Transactional
    @CircuitBreaker(name = "paymentService",
            fallbackMethod = "handleCircuitBreakerFallback")
    public PaymentResponse initiatePayment(PaymentInitiateRequest request) {

        // ── Step 1: Idempotency check ────────────────────────────────────────
        // Before creating anything, check if a PENDING payment already exists
        // for this orderId. Handles client retry after 503 fallback response.
        Optional<Payment> existingPending = paymentRepository
                .findByOrderIdAndPaymentStatus(
                        request.getOrderId(), PaymentStatus.PENDING);

        if (existingPending.isPresent()) {
            log.warn("Duplicate payment attempt — returning existing PENDING " +
                            "paymentId={} for orderId={}",
                    existingPending.get().getPaymentId(), request.getOrderId());
            return mapToResponse(existingPending.get());
        }

        // ── Step 2: Validate amount BEFORE network call ──────────────────────
        // Fail fast — don't call Order Service if request is invalid
        if (request.getAmount() == null || request.getAmount().signum() <= 0) {
            throw new InvalidPaymentRequestException(
                    "Payment amount must be greater than zero");
        }

        // ── Step 3: Fetch order via Feign ────────────────────────────────────
        // This is the downstream call protected by @CircuitBreaker.
        // FeignException.NotFound (404) = order doesn't exist = business error.
        // It is caught here and re-thrown as InvalidPaymentRequestException
        // which is listed in ignore-exceptions in yml — circuit stays CLOSED.
        // Only real system failures (timeout, connection refused) open the circuit.
        OrderResponse order;
        try {
            order = orderClient.getOrderById(request.getOrderId());
        } catch (feign.FeignException.NotFound e) {
            // 404 from Order Service = business error, not system failure
            // Should NOT trigger circuit breaker — throw business exception
            // ignore-exceptions in yml ensures circuit stays CLOSED for this
            log.warn("Order not found in Order Service — orderId={}",
                    request.getOrderId());
            throw new InvalidPaymentRequestException(
                    "Order not found with ID: " + request.getOrderId());
        } catch (feign.FeignException e) {
            // Any other Feign error (500, 503 etc.) = system failure
            // Let it propagate — circuit breaker will count it and may open
            log.error("Feign error calling Order Service — orderId={} status={}",
                    request.getOrderId(), e.status());
            throw e;
        }

        // ── Step 4: Determine final amount ───────────────────────────────────
        // Use discountedAmount if available, else totalAmount
        // discountedAmount is populated only when a coupon/discount was applied
        BigDecimal finalAmount = order.getDiscountedAmount() != null
                ? order.getDiscountedAmount()
                : order.getTotalAmount();

        // ── Step 5: Create Stripe PaymentIntent ──────────────────────────────
        // Creates a payment intent in Stripe — NOT a charge yet
        // Returns clientSecret which frontend uses to confirm with card details
        // If Stripe fails, log and continue — payment still saved as PENDING
        // Client can use /retry endpoint later
        String stripeIntentId     = null;
        String stripeClientSecret = null;

        try {
            PaymentIntent intent = stripeService.createPaymentIntent(
                    finalAmount, request.getOrderId());
            stripeIntentId     = intent.getId();
            stripeClientSecret = intent.getClientSecret();

            log.info("Stripe PaymentIntent created — intentId={} for orderId={}",
                    stripeIntentId, request.getOrderId());

        } catch (StripeException e) {
            // Stripe API failure — don't block payment creation
            // Payment saved as PENDING — can be retried via /retry endpoint
            log.error("Stripe PaymentIntent creation failed for orderId={}: {}",
                    request.getOrderId(), e.getMessage());
        }

        // ── Step 6: Persist payment record ───────────────────────────────────
        Payment payment = new Payment();
        payment.setOrderId(request.getOrderId());
        payment.setAmount(finalAmount);
        payment.setPaymentMethod(request.getPaymentMethod());
        payment.setPaymentStatus(PaymentStatus.PENDING);
        payment.setTransactionId(UUID.randomUUID().toString());
        payment.setStripePaymentIntentId(stripeIntentId);
        payment.setStripeClientSecret(stripeClientSecret);
        payment.setMessage("Payment initiated successfully");

        // saveAndFlush forces immediate DB write
        // Ensures @CreationTimestamp and @UpdateTimestamp are populated
        // before the response is built and returned
        Payment saved = paymentRepository.saveAndFlush(payment);

        log.info("Payment initiated — paymentId={}, orderId={}, amount={}, " +
                        "stripeIntentId={}",
                saved.getPaymentId(), saved.getOrderId(),
                saved.getAmount(), saved.getStripePaymentIntentId());

        return mapToResponse(saved);
    }

    // ─── Circuit Breaker Fallback ─────────────────────────────────────────────
    // Called ONLY when a real system failure occurs — connection refused,
    // timeout, 5xx from Order Service.
    // Business errors (InvalidPaymentRequestException) are re-thrown here
    // so they return proper 400 responses instead of a fake PENDING response.
    // Returns graceful PENDING response for genuine system outages only.

    public PaymentResponse handleCircuitBreakerFallback(
            PaymentInitiateRequest request, Exception e) {

        // Re-throw business exceptions — these should return 400 not PENDING
        // InvalidPaymentRequestException = order not found, invalid amount etc.
        // These are NOT system failures — client must fix the request
        if (e instanceof InvalidPaymentRequestException) {
            log.warn("Business error intercepted in fallback — re-throwing. " +
                    "orderId={} reason={}", request.getOrderId(), e.getMessage());
            throw (InvalidPaymentRequestException) e;
        }

        // Only reach here for genuine system failures
        // e.g. Order Service is down, connection refused, timeout
        log.error("Circuit breaker OPEN — Order Service unavailable. " +
                "orderId={}, reason={}", request.getOrderId(), e.getMessage());

        return PaymentResponse.builder()
                .orderId(request.getOrderId())
                .paymentStatus(PaymentStatus.PENDING)
                .message("Payment service is temporarily unavailable. " +
                        "Your payment will be retried.")
                .build();
    }

    // ─── Get Payment by ID ────────────────────────────────────────────────────

    @Override
    @Transactional
    public PaymentResponse getPaymentById(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .map(this::mapToResponse)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found with ID: " + paymentId));
    }

    // ─── Get Payments by Order ID ─────────────────────────────────────────────

    @Override
    @Transactional
    public List<PaymentResponse> getPaymentsByOrderId(Long orderId) {
        List<Payment> payments = paymentRepository.findByOrderId(orderId);
        if (payments.isEmpty()) {
            throw new PaymentNotFoundException(
                    "No payments found for orderId: " + orderId);
        }
        return payments.stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // ─── Update Payment Status ────────────────────────────────────────────────
    // Also syncs with Stripe when transitioning to SUCCESS or FAILED

    @Override
    @Transactional
    public List<PaymentResponse> updatePaymentStatus(
            UUID paymentId, PaymentUpdateRequest request) {

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found with ID: " + paymentId));

        validateStatusTransition(
                payment.getPaymentStatus(), request.getPaymentStatus());

        // ── Sync with Stripe ──────────────────────────────────────────────────
        if (payment.getStripePaymentIntentId() != null) {

            if (request.getPaymentStatus() == PaymentStatus.SUCCESS) {
                // Confirm the PaymentIntent in Stripe — simulates card charge
                // In production: frontend already confirmed via Stripe.js
                // This backend confirm is for testing/manual flows
                try {
                    PaymentIntent confirmed = stripeService.confirmPaymentIntent(
                            payment.getStripePaymentIntentId());
                    log.info("Stripe confirmed — intentId={} stripeStatus={}",
                            confirmed.getId(), confirmed.getStatus());
                } catch (StripeException e) {
                    log.error("Stripe confirm failed for paymentId={}: {}",
                            paymentId, e.getMessage());
                    // Log but don't block — allow local status update
                }

            } else if (request.getPaymentStatus() == PaymentStatus.FAILED
                    || request.getPaymentStatus() == PaymentStatus.CANCELLED) {
                // Cancel the PaymentIntent in Stripe
                try {
                    stripeService.cancelPaymentIntent(
                            payment.getStripePaymentIntentId());
                    log.info("Stripe PaymentIntent cancelled for paymentId={}",
                            paymentId);
                } catch (StripeException e) {
                    log.error("Stripe cancel failed for paymentId={}: {}",
                            paymentId, e.getMessage());
                }
            }
        }

        // ── Update local DB ───────────────────────────────────────────────────
        payment.setPaymentStatus(request.getPaymentStatus());

        if (request.getTransactionId() != null) {
            payment.setTransactionId(request.getTransactionId());
        }
        if (request.getFailureReason() != null) {
            payment.setFailureReason(request.getFailureReason());
        }

        payment.setMessage("Payment status updated to " + request.getPaymentStatus());

        // saveAndFlush — ensures @UpdateTimestamp is populated before return
        Payment updated = paymentRepository.saveAndFlush(payment);

        log.info("Payment status updated — paymentId={}, newStatus={}",
                updated.getPaymentId(), updated.getPaymentStatus());

        return List.of(mapToResponse(updated));
    }

    // ─── Cancel Payment ───────────────────────────────────────────────────────

    @Override
    @Transactional
    public PaymentResponse cancelPayment(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found with ID: " + paymentId));

        if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new InvalidPaymentRequestException(
                    "Only PENDING payments can be cancelled. Current status: "
                            + payment.getPaymentStatus());
        }

        // ── Cancel in Stripe ──────────────────────────────────────────────────
        if (payment.getStripePaymentIntentId() != null) {
            try {
                stripeService.cancelPaymentIntent(
                        payment.getStripePaymentIntentId());
                log.info("Stripe PaymentIntent cancelled for paymentId={}",
                        paymentId);
            } catch (StripeException e) {
                log.error("Stripe cancel failed for paymentId={}: {}",
                        paymentId, e.getMessage());
                // Don't block local cancellation even if Stripe fails
            }
        }

        payment.setPaymentStatus(PaymentStatus.CANCELLED);
        payment.setMessage("Payment cancelled by user");

        Payment saved = paymentRepository.saveAndFlush(payment);

        log.info("Payment cancelled — paymentId={}", saved.getPaymentId());
        return mapToResponse(saved);
    }

    // ─── Delete Payment ───────────────────────────────────────────────────────

    @Override
    @Transactional
    public void deletePayment(UUID paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new PaymentNotFoundException(
                    "Cannot delete: Payment not found with ID: " + paymentId);
        }
        paymentRepository.deleteById(paymentId);
        log.info("Payment deleted — paymentId={}", paymentId);
    }

    // ─── Map to Response ──────────────────────────────────────────────────────

    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
                .paymentId(payment.getPaymentId())
                .orderId(payment.getOrderId())
                .amount(payment.getAmount())
                .paymentStatus(payment.getPaymentStatus())
                .paymentMethod(payment.getPaymentMethod())
                .transactionId(payment.getTransactionId())
                .stripePaymentIntentId(payment.getStripePaymentIntentId())
                .stripeClientSecret(payment.getStripeClientSecret())
                .message(payment.getMessage())
                .failureReason(payment.getFailureReason())
                .createdAt(payment.getCreatedAt())
                .updatedAt(payment.getUpdatedAt())
                .build();
    }

    // ─── Status Transition Validator ──────────────────────────────────────────
    // Enforces valid payment lifecycle:
    // CANCELLED → nothing (terminal)
    // FAILED    → nothing (terminal)
    // SUCCESS   → only FAILED allowed (chargeback scenario)
    // PENDING   → any transition allowed

    private void validateStatusTransition(
            PaymentStatus current, PaymentStatus next) {
        boolean illegal = switch (current) {
            case CANCELLED, FAILED -> true;
            case SUCCESS           -> next != PaymentStatus.FAILED;
            default                -> false;
        };
        if (illegal) {
            throw new InvalidPaymentRequestException(
                    "Cannot transition payment from " + current + " to " + next);
        }
    }
}