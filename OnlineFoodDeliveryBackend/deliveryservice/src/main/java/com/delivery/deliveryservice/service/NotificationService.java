package com.delivery.deliveryservice.service;


import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.notification.NotificationRequest;

public interface NotificationService {
    ApiResponse<String> sendNotification(NotificationRequest request);
}