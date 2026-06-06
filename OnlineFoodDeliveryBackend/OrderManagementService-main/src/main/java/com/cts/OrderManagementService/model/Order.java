package com.cts.OrderManagementService.model;

import com.cts.OrderManagementService.model.enums.OrderStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

import java.time.LocalDateTime;

@Entity
@Table(name = "orders")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderId;

    @Column(nullable = false)
    private String customerId;

    @Column(nullable = false)
    private Long restaurantId;

    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal sgst;
    private BigDecimal cgst;
    private BigDecimal deliveryCharge;
    private BigDecimal totalAmount;

    private String couponCode;

    /** Cart that created this order — stored so we can look up line-items via GET /orders/{id}/items */
    private Long cartId;

    // Stored at order placement time — so delivery agents see customer info without a separate lookup
    private String deliveryAddress;
    private String pincode;

    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PENDING;

    /** Customer star rating (1–5), set after delivery */
    private Integer rating;

    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt;
}
