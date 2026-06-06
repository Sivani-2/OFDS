package com.cts.OrderManagementService.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CartItemRequest {
    @NotNull
    private Long itemId;
//    @NotBlank
//    private String itemName;
    @Min(1) private int quantity;
//    @NotNull private BigDecimal unitPrice;
}
