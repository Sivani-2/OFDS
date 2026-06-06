package com.cts.MenuService_Management.dto;

import jakarta.validation.constraints.*;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MenuRequestDTO {

    @NotBlank(message = "Item name must not be blank")
    private String name;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @Positive(message = "Price must be a positive value")
    private double price;

    @NotNull(message = "Restaurant ID is required")
    private Long restaurantId;

    @NotBlank(message = "Pincode must not be blank")
    @Pattern(regexp = "\\d{6}", message = "Pincode must be a 6-digit number")
    private String pincode;

    private boolean isVeg;

    @NotBlank(message = "Cuisine type must not be blank")
    private String cuisineType;

    private boolean available;

    private String imageUrl;    // optional — base64 data URL or hosted image URL
}


