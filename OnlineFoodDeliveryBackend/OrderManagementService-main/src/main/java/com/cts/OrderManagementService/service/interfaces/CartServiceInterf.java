package com.cts.OrderManagementService.service.interfaces;

import com.cts.OrderManagementService.dto.CartItemRequest;
import com.cts.OrderManagementService.dto.CartResponse;
import com.cts.OrderManagementService.model.Cart;

public interface CartServiceInterf {
    Cart getOrCreateCart(String customerId, Long restaurantId);
    Cart addItem(String customerId, Long restaurantId, CartItemRequest req);
    Cart updateQuantity(Long cartId, Long cartItemId, int newQty);
    Cart removeItem(Long cartId, Long cartItemId);
    Cart applyCoupon(Long cartId, String couponCode);
    CartResponse calculateCart(Long cartId, boolean isFirstTimeUser);


}
