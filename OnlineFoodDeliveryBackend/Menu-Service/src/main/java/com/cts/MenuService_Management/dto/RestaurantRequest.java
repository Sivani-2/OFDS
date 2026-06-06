package com.cts.MenuService_Management.dto;

import lombok.Data;

@Data
public class RestaurantRequest {
    private String name;
    private String description;
    private String address;
    private String pincode;
    private String cuisineType;
    private String imageUrl;
    private String openingTime;
    private String closingTime;
    private String ownerId;
}
