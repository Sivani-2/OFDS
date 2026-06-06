package com.cts.MenuService_Management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "restaurants")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Restaurant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long restaurantId;

    @Column(nullable = false)
    private String name;

    private String description;
    private String address;
    private String pincode;
    private String cuisineType;
    private String imageUrl;
    private String openingTime;
    private String closingTime;

    @Column(nullable = false)
    private String ownerId;

    @Column(nullable = false)
    @Builder.Default
    private boolean approved = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Builder.Default
    private double rating = 0.0;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
