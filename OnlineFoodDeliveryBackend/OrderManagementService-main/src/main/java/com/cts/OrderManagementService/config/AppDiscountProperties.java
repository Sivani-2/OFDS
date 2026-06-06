package com.cts.OrderManagementService.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "app.discount")
public class AppDiscountProperties {
    private double firstTimeUser;
    private Map<String, Double> coupons;
}