package com.delivery.deliveryservice.service.impl;

import com.delivery.deliveryservice.client.CustomerClient;
import com.delivery.deliveryservice.client.OrderClient;
import com.delivery.deliveryservice.dto.clientresponse.CustomerResponse;
import com.delivery.deliveryservice.dto.clientresponse.OrderResponse;
import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.delivery.CreateDeliveryRequest;
import com.delivery.deliveryservice.dto.delivery.DeliveryResponse;
import com.delivery.deliveryservice.dto.delivery.UpdateStatusRequest;
import com.delivery.deliveryservice.dto.notification.NotificationRequest;
import com.delivery.deliveryservice.dto.otp.OtpResponse;
import com.delivery.deliveryservice.entity.Delivery;
import com.delivery.deliveryservice.enums.DeliveryStatus;
import com.delivery.deliveryservice.enums.Role;
import com.delivery.deliveryservice.exception.DeliveryNotFoundException;
import com.delivery.deliveryservice.exception.DuplicateDeliveryException;
import com.delivery.deliveryservice.exception.OtpVerificationException;
import com.delivery.deliveryservice.repository.DeliveryRepository;
import com.delivery.deliveryservice.service.DeliveryService;
import com.delivery.deliveryservice.service.NotificationService;
import com.delivery.deliveryservice.service.OtpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.delivery.deliveryservice.dto.delivery.LocationDto;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeliveryServiceImpl implements DeliveryService {

    private final DeliveryRepository deliveryRepository;
    private final OtpService otpService;
    private final NotificationService notificationService;
    private final OrderClient orderClient;
    private final CustomerClient customerClient;

    /** In-memory store for agent GPS coordinates — keyed by orderId */
    private final ConcurrentHashMap<Long, LocationDto> agentLocations = new ConcurrentHashMap<>();

    // ─── Create Delivery ──────────────────────────────────────────────────────

    @Override
    @Transactional
    public ApiResponse<DeliveryResponse> createDelivery(CreateDeliveryRequest request) {
        log.info("Creating delivery for orderId={}, agentId={}",
                request.getOrderId(), request.getAgentId());

        // ── 1. Prevent duplicate delivery for same order ────────────────
        if (deliveryRepository.existsByOrderId(request.getOrderId())) {
            throw new DuplicateDeliveryException(
                    "Delivery already exists for orderId: " + request.getOrderId());
        }

        // ── 2. Validate order exists ────────────────────────────────────
        OrderResponse order = orderClient.getOrderById(request.getOrderId());
        log.info("Order validated — orderId={}, customerId={}, status={}",
                order.getOrderId(), order.getCustomerId(), order.getOrderStatus());

        // ── 3. Validate agent role — resilient: a transient customer-service
        //    failure never blocks delivery creation; admin has vetted the agent ──
        String agentName = request.getAgentId();
        try {
            CustomerResponse agent = customerClient.getCustomerById(request.getAgentId());
            if (agent.getRole() != null && agent.getRole() != Role.DELIVERY_AGENT) {
                throw new IllegalArgumentException(
                        "Customer ID " + request.getAgentId()
                                + " cannot be assigned as delivery agent. Role found: "
                                + agent.getRole());
            }
            agentName = (agent.getName() != null) ? agent.getName() : agentName;
            log.info("Agent validated — agentId={}, name={}, role={}",
                    agent.getCustomerId(), agent.getName(), agent.getRole());
        } catch (IllegalArgumentException ex) {
            throw ex;   // role mismatch is a hard stop
        } catch (Exception ex) {
            log.warn("Could not validate agent role for agentId={} (proceeding with assignment): {}",
                    request.getAgentId(), ex.getMessage());
        }

        // ── 4. Fetch customer name + address and persist delivery record ──
        String customerName = null;
        String deliveryAddress = null;
        try {
            CustomerResponse customer = customerClient.getCustomerById(order.getCustomerId());
            if (customer != null) {
                customerName    = customer.getName();
                deliveryAddress = customer.getAddress();
            }
        } catch (Exception ex) {
            log.warn("Could not fetch customer info for customerId={}: {}",
                    order.getCustomerId(), ex.getMessage());
        }

        Delivery delivery = Delivery.builder()
                .orderId(request.getOrderId())
                .restaurantId(order.getRestaurantId())   // store so frontend never needs order-service
                .customerName(customerName)
                .deliveryAddress(deliveryAddress)
                .orderCreatedAt(order.getCreatedAt())
                .agentId(request.getAgentId())
                .status(DeliveryStatus.ASSIGNED)
                .estimatedTimeOfArrival(request.getEstimatedTimeOfArrival())
                .build();

        delivery = deliveryRepository.save(delivery);
        log.info("Delivery persisted — deliveryId={}", delivery.getDeliveryId());

        // ── 5. Generate OTP and notify customer ─────────────────────────
        ApiResponse<OtpResponse> otpResponse = otpService.generateOtp(request.getOrderId());

        if (otpResponse.isSuccess()) {
            String generatedOtp = otpResponse.getData().getOtpCode();
            delivery.setOtp(generatedOtp);
            deliveryRepository.save(delivery);
            log.info("OTP linked to deliveryId={}", delivery.getDeliveryId());

            try {
                CustomerResponse customer = customerClient.getCustomerById(order.getCustomerId());
                notificationService.sendNotification(NotificationRequest.builder()
                        .orderId(String.valueOf(request.getOrderId()))
                        .message("Hi " + customer.getName()
                                + ", your delivery agent " + agentName
                                + " has been assigned to your order."
                                + " Your delivery OTP is: " + generatedOtp
                                + ". Estimated arrival: "
                                + request.getEstimatedTimeOfArrival())
                        .type("SMS")
                        .build());
            } catch (Exception ex) {
                log.warn("Could not send delivery assignment notification for orderId={}: {}",
                        request.getOrderId(), ex.getMessage());
            }
        } else {
            log.warn("OTP generation failed for orderId={}: {}",
                    request.getOrderId(), otpResponse.getError());
        }

        return ApiResponse.success("Delivery created successfully", toResponse(delivery));
    }

    // ─── Update Status ────────────────────────────────────────────────────────

    @Override
    @Transactional
    public ApiResponse<DeliveryResponse> updateStatus(Long orderId, UpdateStatusRequest request) {
        log.info("Updating delivery status for orderId={} to {}", orderId, request.getStatus());

        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new DeliveryNotFoundException(
                        "Delivery not found for orderId: " + orderId));

        if (request.getStatus() == DeliveryStatus.DELIVERED) {

            // ── OTP verification required before marking DELIVERED ──────
            validateAndVerifyOtp(orderId, request.getOtp());

            // ── Sync order status to DELIVERED ──────────────────────────
            try {
                orderClient.updateOrderStatus(orderId, "DELIVERED");
                log.info("Order #{} synced to DELIVERED after successful delivery", orderId);
            } catch (Exception ex) {
                log.warn("Could not sync order status to DELIVERED for orderId={}: {}",
                        orderId, ex.getMessage());
            }

            // ── Send delivery confirmation notification ──────────────────
            try {
                CustomerResponse agent = customerClient.getCustomerById(delivery.getAgentId());
                notificationService.sendNotification(NotificationRequest.builder()
                        .orderId(String.valueOf(orderId))
                        .message("Your order has been delivered successfully by "
                                + agent.getName() + ". Thank you for ordering!")
                        .type("EMAIL")
                        .build());
            } catch (Exception ex) {
                log.warn("Could not send delivery-complete notification for orderId={}: {}",
                        orderId, ex.getMessage());
            }

        } else {
            // Status update notification for PICKED_UP / OUT_FOR_DELIVERY
            try {
                notificationService.sendNotification(NotificationRequest.builder()
                        .orderId(String.valueOf(orderId))
                        .message("Your delivery status has been updated to: "
                                + request.getStatus())
                        .type("SMS")
                        .build());
            } catch (Exception ex) {
                log.warn("Could not send status-update notification for orderId={}: {}",
                        orderId, ex.getMessage());
            }
        }

        delivery.setStatus(request.getStatus());
        deliveryRepository.save(delivery);
        log.info("Delivery status updated to {} for orderId={}", request.getStatus(), orderId);

        return ApiResponse.success("Delivery status updated successfully", toResponse(delivery));
    }

    // ─── Track Delivery ───────────────────────────────────────────────────────

    @Override
    public ApiResponse<DeliveryResponse> trackByOrderId(Long orderId) {
        log.info("Tracking delivery for orderId={}", orderId);
        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new DeliveryNotFoundException(
                        "Delivery not found for orderId: " + orderId));
        return ApiResponse.success("Delivery fetched successfully", toResponse(delivery));
    }

    // ─── Get All Deliveries For An Agent ─────────────────────────────────────

    @Override
    public ApiResponse<List<DeliveryResponse>> getDeliveriesByAgent(String agentId) {
        log.info("Fetching all deliveries for agentId={}", agentId);
        List<DeliveryResponse> responses = deliveryRepository.findByAgentId(agentId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
        return ApiResponse.success("Deliveries fetched for agent", responses);
    }

    // ─── Agent Location (in-memory real-time GPS) ────────────────────────────

    @Override
    public void updateAgentLocation(Long orderId, double lat, double lng) {
        agentLocations.put(orderId, new LocationDto(lat, lng));
        log.debug("Location updated for orderId={}: lat={}, lng={}", orderId, lat, lng);
    }

    @Override
    public LocationDto getAgentLocation(Long orderId) {
        return agentLocations.get(orderId);   // null if agent hasn't shared yet
    }

    // ─── Private Helpers ──────────────────────────────────────────────────────

    private void validateAndVerifyOtp(Long orderId, String otp) {
        if (otp == null || otp.isBlank()) {
            throw new OtpVerificationException("OTP is required to mark delivery as DELIVERED");
        }
        ApiResponse<Boolean> verifyResponse = otpService.verifyOtp(orderId, otp);
        if (!verifyResponse.isSuccess() || !Boolean.TRUE.equals(verifyResponse.getData())) {
            throw new OtpVerificationException(
                    verifyResponse.getError() != null
                            ? verifyResponse.getError()
                            : "OTP verification failed");
        }
        log.info("OTP verified successfully for orderId={}", orderId);
    }

    private DeliveryResponse toResponse(Delivery delivery) {
        // For old records where fields were not stored, try to fetch from order/customer service
        Long restaurantId    = delivery.getRestaurantId();
        String orderCreatedAt = delivery.getOrderCreatedAt();
        String customerName  = delivery.getCustomerName();
        String deliveryAddress = delivery.getDeliveryAddress();

        if (restaurantId == null || orderCreatedAt == null) {
            try {
                OrderResponse order = orderClient.getOrderById(delivery.getOrderId());
                if (restaurantId == null)    restaurantId    = order.getRestaurantId();
                if (orderCreatedAt == null)  orderCreatedAt  = order.getCreatedAt();
                // Also back-fill customer info if missing
                if (customerName == null || deliveryAddress == null) {
                    try {
                        CustomerResponse customer = customerClient.getCustomerById(order.getCustomerId());
                        if (customer != null) {
                            if (customerName == null)   customerName   = customer.getName();
                            if (deliveryAddress == null) deliveryAddress = customer.getAddress();
                        }
                    } catch (Exception ex) {
                        log.warn("Could not back-fill customer info for orderId={}", delivery.getOrderId());
                    }
                }
            } catch (Exception ex) {
                log.warn("Could not fetch order details for delivery orderId={}: {}",
                        delivery.getOrderId(), ex.getMessage());
            }
        }

        return DeliveryResponse.builder()
                .deliveryId(delivery.getDeliveryId())
                .orderId(delivery.getOrderId())
                .restaurantId(restaurantId)
                .agentId(delivery.getAgentId())
                .status(delivery.getStatus())
                .otp(delivery.getOtp())
                .estimatedTimeOfArrival(delivery.getEstimatedTimeOfArrival())
                .orderCreatedAt(orderCreatedAt)
                .customerName(customerName)
                .deliveryAddress(deliveryAddress)
                .pincode(delivery.getPincode())
                .createdAt(delivery.getCreatedAt())
                .updatedAt(delivery.getUpdatedAt())
                .build();
    }
}
