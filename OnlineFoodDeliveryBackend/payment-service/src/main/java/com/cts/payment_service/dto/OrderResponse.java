package com.cts.payment_service.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.math.BigDecimal;


@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderResponse {

    private Long orderId;
    private BigDecimal totalAmount;

    @JsonProperty("discountAmount")
    private BigDecimal discountedAmount;

}
