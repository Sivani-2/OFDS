package com.delivery.deliveryservice.dto.clientresponse;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderResponse {
    private Long orderId;
    private String customerId;
    private Long restaurantId;
    private BigDecimal totalAmount;
    private BigDecimal discountedAmount;
    private String orderStatus;
    private String status;           // backend field name (alias for orderStatus)
    private String createdAt;        // ISO string after Jackson fix
}
