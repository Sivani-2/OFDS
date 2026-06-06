package com.cts.MenuService_Management.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RestaurantResponse {
    private Long restaurantId;
    private String name;
    private String description;
    private String address;
    private String pincode;
    private String cuisineType;
    private String imageUrl;
    private String openingTime;
    private String closingTime;
    private String ownerId;
    private boolean approved;
    private boolean active;
    private double rating;
    private LocalDateTime createdAt;
}
