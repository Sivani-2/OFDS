package com.delivery.deliveryservice.service;



import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.delivery.CreateDeliveryRequest;
import com.delivery.deliveryservice.dto.delivery.DeliveryResponse;
import com.delivery.deliveryservice.dto.delivery.UpdateStatusRequest;

import com.delivery.deliveryservice.dto.delivery.LocationDto;

import java.util.List;

public interface DeliveryService {
    ApiResponse<DeliveryResponse> createDelivery(CreateDeliveryRequest request);
    ApiResponse<DeliveryResponse> updateStatus(Long orderId, UpdateStatusRequest request);
    ApiResponse<DeliveryResponse> trackByOrderId(Long orderId);
    ApiResponse<List<DeliveryResponse>> getDeliveriesByAgent(String agentId);

    /** Store agent GPS coordinates in memory (no DB needed for real-time location) */
    void updateAgentLocation(Long orderId, double lat, double lng);

    /** Get the latest known GPS location for an agent, or null if not yet shared */
    LocationDto getAgentLocation(Long orderId);
}
