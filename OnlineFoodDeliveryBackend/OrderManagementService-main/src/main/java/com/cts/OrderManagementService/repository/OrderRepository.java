package com.cts.OrderManagementService.repository;

import com.cts.OrderManagementService.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByCustomerId(String customerId);
    List<Order> findByRestaurantId(Long restaurantId);
}