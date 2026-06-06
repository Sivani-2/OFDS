
package com.cts.MenuService_Management.dto;

import lombok.*;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MenuResponseDTO {

    private Long itemId;
    private String name;
    private String description;
    private double price;
    private Long restaurantId;
    private String pincode;
    private boolean isVeg;
    private String cuisineType;
    private boolean available;
    private String imageUrl;           // base64 data URL or hosted image URL (null if not set)
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}