package com.cts.OrderManagementService.repository;

import com.cts.OrderManagementService.model.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
}