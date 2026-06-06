package com.cts.OrderManagementService.dto;

import com.cts.OrderManagementService.model.CartItem;
import com.cts.OrderManagementService.model.enums.OrderStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
public class InvoiceResponse {
    private Long orderId;
    private String customerId;
    private Long restaurantId;
    private String restaurantName;       // fetched from Restaurant MS
    private List<CartItem> items;
    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal sgstAmount;       // 2.5%
    private BigDecimal cgstAmount;       // 2.5%
    private BigDecimal totalTax;         // 5%
    private BigDecimal deliveryCharge;
    private BigDecimal grandTotal;
    private OrderStatus status;
    private LocalDateTime orderedAt;
}