package com.cts.payment_service.service;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.param.PaymentIntentCancelParams;
import com.stripe.param.PaymentIntentConfirmParams;
import com.stripe.param.PaymentIntentCreateParams;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@Slf4j
public class StripeService {

    @Value("${stripe.secret-key}")
    private String secretKey;

    @Value("${stripe.currency}")
    private String currency;

    @PostConstruct
    public void init() {
        Stripe.apiKey = secretKey;
        // @PostConstruct runs after all @Value fields are injected
        // Sets the global Stripe API key once at startup
        // All subsequent Stripe SDK calls use this key automatically
        log.info("Stripe payment gateway initialized successfully");
    }

    // ── Create PaymentIntent ──────────────────────────────────────────────────
    // PaymentIntent = Stripe's representation of a payment attempt
    // Created when user clicks Pay — NOT when card is actually charged
    // Returns clientSecret which frontend uses to collect card details
    // and confirm the payment via Stripe.js

    public PaymentIntent createPaymentIntent(
            BigDecimal amount, Long orderId) throws StripeException {


        long amountInSmallestUnit = amount
                .multiply(BigDecimal.valueOf(100))
                .longValue();

        PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                .setAmount(amountInSmallestUnit)
                .setCurrency(currency)
                .putMetadata("orderId", String.valueOf(orderId))
                .addPaymentMethodType("card")
                .build();

        PaymentIntent intent = PaymentIntent.create(params);

        log.info("Stripe PaymentIntent created — intentId={} status={} orderId={}",
                intent.getId(), intent.getStatus(), orderId);

        return intent;

    }


    public PaymentIntent confirmPaymentIntent(
            String paymentIntentId) throws StripeException {

        PaymentIntent intent = PaymentIntent.retrieve(paymentIntentId);

        PaymentIntentConfirmParams params = PaymentIntentConfirmParams.builder()
                .setPaymentMethod("pm_card_visa")
                .build();

        PaymentIntent confirmed = intent.confirm(params);

        log.info("Stripe PaymentIntent confirmed — intentId={} status={}",
                confirmed.getId(), confirmed.getStatus());

        return confirmed;
    }


    public PaymentIntent cancelPaymentIntent(
            String paymentIntentId) throws StripeException {

        PaymentIntent intent = PaymentIntent.retrieve(paymentIntentId);

        PaymentIntentCancelParams params = PaymentIntentCancelParams.builder()
                .setCancellationReason(
                        PaymentIntentCancelParams.CancellationReason.REQUESTED_BY_CUSTOMER)
                .build();

        PaymentIntent cancelled = intent.cancel(params);

        log.info("Stripe PaymentIntent cancelled — intentId={} status={}",
                cancelled.getId(), cancelled.getStatus());

        return cancelled;

    }


    public PaymentIntent retrievePaymentIntent(
            String paymentIntentId) throws StripeException {
        return PaymentIntent.retrieve(paymentIntentId);
    }
}