package com.cts.OrderManagementService.controller;

import com.cts.OrderManagementService.dto.CartItemRequest;
import com.cts.OrderManagementService.dto.CartResponse;
import com.cts.OrderManagementService.model.Cart;
import com.cts.OrderManagementService.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
@Validated
@Tag(name = "Cart", description = "to manage the cart")
public class CartController {

    private final CartService cartService;

    @PostMapping("/add")
    @Operation(summary = "Add item to cart",
            description = "Creates cart if doesn't exists and adds the item to cart when the button is clicked")
    public ResponseEntity<Cart> addItem(
            @RequestParam String customerId,
            @RequestParam Long restaurantId,
            @Valid @RequestBody CartItemRequest req) {
        return ResponseEntity.ok(cartService.addItem(customerId, restaurantId, req));
    }

    @PutMapping("/{cartId}/item/{cartItemId}/quantity")
    @Operation(summary = "Update quantity of the item",
            description = "Updates the quantity of the selected item when the button is clicked")
    public ResponseEntity<Cart> updateQty(
            @PathVariable Long cartId,
            @PathVariable Long cartItemId,
            @RequestParam int quantity) {
        return ResponseEntity.ok(cartService.updateQuantity(cartId, cartItemId, quantity));
    }

    @DeleteMapping("/{cartId}/item/{cartItemId}")
    @Operation(summary = "Delete the item",
            description = "Deletes the selected item from cart when the button is clicked")
    public ResponseEntity<Cart> removeItem(
            @PathVariable Long cartId,
            @PathVariable Long cartItemId) {
        return ResponseEntity.ok(cartService.removeItem(cartId, cartItemId));
    }

    @PutMapping("/{cartId}/coupon")
    @Operation(summary = "Apply the coupon",
            description = "Different coupons are applied to the order depending on the customer, order and payment method")
    public ResponseEntity<Cart> applyCoupon(
            @PathVariable Long cartId,
            @RequestParam String couponCode) {
        return ResponseEntity.ok(cartService.applyCoupon(cartId, couponCode));
    }

    @GetMapping("/{cartId}/summary")
    @Operation(summary = "Generate summary",
            description = "Order summary containing all the details is generated")
    public ResponseEntity<CartResponse> summary(
            @PathVariable Long cartId,
            @RequestParam(defaultValue = "false") boolean firstTimeUser) {
        return ResponseEntity.ok(cartService.calculateCart(cartId, firstTimeUser));
    }
}
