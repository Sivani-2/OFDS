package com.cts.OrderManagementService.dto;

import com.cts.OrderManagementService.model.CartItem;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@AllArgsConstructor
public class CartResponse {
    private Long cartId;
    private String customerId;
    private Long restaurantId;
    private List<CartItem> items;
    private String couponCode;
    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal sgst;
    private BigDecimal cgst;
    private BigDecimal deliveryCharge;
    private BigDecimal totalAmount;
}