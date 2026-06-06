package com.delivery.deliveryservice.service.impl;

import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.notification.NotificationRequest;
import com.delivery.deliveryservice.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    @Override
    public ApiResponse<String> sendNotification(NotificationRequest request) {
        log.info("[NOTIFICATION] Sending {} to orderId={}",
                request.getType(), request.getOrderId());

        String channel = (request.getType() != null) ? request.getType().toUpperCase() : "SMS";

        switch (channel) {
            case "EMAIL" -> log.info("[EMAIL] To orderId={} | Body: {}", request.getOrderId(), request.getMessage());
            case "SMS"   -> log.info("[SMS]   To orderId={} | Body: {}", request.getOrderId(), request.getMessage());
            default      -> log.info("[PUSH]  To orderId={} | Body: {}", request.getOrderId(), request.getMessage());
        }

        String result = String.format("[%s] Notification dispatched for orderId=%s", channel, request.getOrderId());
        log.info("Notification dispatched: {}", result);

        return ApiResponse.success("Notification sent", result);
    }
}