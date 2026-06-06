package com.delivery.deliveryservice.entity;

import com.delivery.deliveryservice.enums.DeliveryStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "delivery")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Delivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long deliveryId;

    @Column(nullable = false, unique = true)
    private Long orderId;

    /** Restaurant this order belongs to — populated at delivery creation time */
    private Long restaurantId;

    /** Customer context — stored at creation so agents see name/address without extra lookups */
    private String customerName;
    private String deliveryAddress;
    private String pincode;
    private String orderCreatedAt;

    @Column(nullable = false)
    private String agentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryStatus status;

    private String otp;

    private LocalDateTime estimatedTimeOfArrival;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}