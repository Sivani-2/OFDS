package com.cts.OrderManagementService.dto;


import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MenuItemResponse {
    private Long itemId;

    @JsonProperty("name")
    private String menuName;

    private BigDecimal price;

    private Long restaurantId;

    @JsonProperty("isVeg")
    private Boolean isVeg;

    private Boolean available;
}
