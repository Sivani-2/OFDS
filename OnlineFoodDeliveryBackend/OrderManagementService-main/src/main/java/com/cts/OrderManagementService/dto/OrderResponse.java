package com.cts.OrderManagementService.dto;

import com.cts.OrderManagementService.model.enums.OrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderResponse {

    private Long orderId;
    private String customerId;
    private String customerName;
    private Long restaurantId;

    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal sgst;
    private BigDecimal cgst;
    private BigDecimal deliveryCharge;
    private BigDecimal totalAmount;

    private String couponCode;
    private String deliveryAddress;
    private String pincode;
    private OrderStatus status;
    private Integer rating;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}