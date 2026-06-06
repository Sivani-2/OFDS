package com.cts.OrderManagementService.service;

import com.cts.OrderManagementService.client.CustomerClient;
import com.cts.OrderManagementService.client.MenuClient;
import com.cts.OrderManagementService.config.AppDiscountProperties;
import com.cts.OrderManagementService.dto.CartItemRequest;
import com.cts.OrderManagementService.dto.CartResponse;
import com.cts.OrderManagementService.dto.CustomerResponse;
import com.cts.OrderManagementService.dto.MenuItemResponse;
import com.cts.OrderManagementService.exception.InvalidQuantityException;
import com.cts.OrderManagementService.exception.ResourceNotFoundException;
import com.cts.OrderManagementService.model.Cart;
import com.cts.OrderManagementService.model.CartItem;
import com.cts.OrderManagementService.repository.CartItemRepository;
import com.cts.OrderManagementService.repository.CartRepository;
import com.cts.OrderManagementService.service.interfaces.CartServiceInterf;
import com.cts.OrderManagementService.exception.InvalidCouponException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Slf4j
@Service
@RequiredArgsConstructor
public class CartService implements CartServiceInterf {

    private final CartRepository cartRepo;
    private final CartItemRepository itemRepo;
    private final MenuClient menuClient;
    private final CustomerClient customerClient;

    @Value("${app.tax.sgst}") private double sgstRate;
    @Value("${app.tax.cgst}") private double cgstRate;
    @Value("${app.delivery.free-above}") private double freeDeliveryAbove;
    @Value("${app.delivery.charge}") private double deliveryCharge;
//    @Value("${app.discount.first-time-user}") private double firstTimeDiscount;
//    @Value("#{${app.discount.coupons}}") private Map<String, Double> couponMap;
    private final AppDiscountProperties discountProperties;
    // Create or fetch active cart
    public Cart getOrCreateCart(String customerId, Long restaurantId) {
        log.debug("Fetching or creating cart for customerId={} restaurantId={}", customerId, restaurantId);
        return cartRepo.findByCustomerIdAndRestaurantIdAndIsActiveTrue(customerId, restaurantId)
                .orElseGet(() -> {
                    log.info("No active cart found. Creating new cart for customerId={}", customerId);
                    Cart cart = new Cart();
                    cart.setCustomerId(customerId);
                    cart.setRestaurantId(restaurantId);
                    return cartRepo.save(cart);
                });
    }

    // Add item to cart
    public Cart addItem(String customerId, Long restaurantId, CartItemRequest req) {
        log.info("Adding itemId={} to cart for customerId={}", req.getItemId(), customerId);

        // ── Validate customer exists via CustomerClient ─────────────────────
        // Ensures the customerId is real before creating a cart for them
        CustomerResponse customer = customerClient.getCustomerById(customerId);
        if (customer == null) {
            throw new ResourceNotFoundException(
                    "Customer not found with ID: " + customerId);
        }
        log.info("Customer validated — customerId={}, name={}", customerId, customer.getName());

        // ── Fetch real price from MenuClient — never trust client-sent price ─
        // Same principle as payment service fetching amount from order service
        MenuItemResponse menuItem = menuClient.getMenuItemById(req.getItemId());
        if (menuItem == null) {
            throw new ResourceNotFoundException(
                    "Menu item not found with ID: " + req.getItemId());
        }

        // Validate item belongs to the correct restaurant
        if (!menuItem.getRestaurantId().equals(restaurantId)) {
            throw new ResourceNotFoundException(
                    "Menu item " + req.getItemId()
                            + " does not belong to restaurant " + restaurantId);
        }

        log.info("Menu item validated — itemId={}, name={}, price={}",
                menuItem.getItemId(), menuItem.getMenuName(), menuItem.getPrice());

        Cart cart = getOrCreateCart(customerId, restaurantId);

        cart.getItems().stream()
                .filter(i -> i.getItemId().equals(req.getItemId()))
                .findFirst()
                .ifPresentOrElse(
                        existing -> {
                            log.debug("Item already in cart. Updating quantity for itemId={}",
                                    req.getItemId());
                            existing.setQuantity(existing.getQuantity() + req.getQuantity());
                        },
                        () -> {
                            log.debug("New item. Adding itemId={} to cartId={}",
                                    req.getItemId(), cart.getCartId());
                            CartItem item = new CartItem();
                            item.setCart(cart);
                            item.setItemId(menuItem.getItemId());
                            item.setItemName(menuItem.getMenuName()); // from menu service
                            item.setQuantity(req.getQuantity());
                            item.setUnitPrice(menuItem.getPrice());   // real price, not client price
                            cart.getItems().add(item);
                        }
                );

        Cart saved = cartRepo.save(cart);
        log.info("Cart updated. cartId={} totalItems={}",
                saved.getCartId(), saved.getItems().size());
        return saved;
    }

    // Update quantity of an item
    public Cart updateQuantity(Long cartId, Long cartItemId, int newQty) {
        log.info("Updating quantity for cartId={} cartItemId={} newQty={}",
                cartId, cartItemId, newQty);

        if (newQty < 0) {
            log.warn("Invalid quantity {} for cartItemId={}", newQty, cartItemId);
            throw new InvalidQuantityException("Quantity cannot be negative");
        }

        Cart cart = cartRepo.findById(cartId)
                .orElseThrow(() -> {
                    log.error("Cart not found with ID={}", cartId);
                    return new ResourceNotFoundException("Cart not found with ID: " + cartId);
                });

        CartItem item = cart.getItems().stream()
                .filter(i -> i.getCartItemId().equals(cartItemId))
                .findFirst()
                .orElseThrow(() -> {
                    log.error("CartItem not found with ID={} in cartId={}", cartItemId, cartId);
                    return new ResourceNotFoundException("Cart item not found with ID: " + cartItemId);
                });

        if (newQty == 0) {
            log.info("Quantity is 0. Removing cartItemId={} from cartId={}", cartItemId, cartId);
            itemRepo.deleteById(cartItemId);
            cart.getItems().remove(item);
        } else {
            item.setQuantity(newQty);
        }

        return cartRepo.save(cart);
    }

    // Remove item from cart
    public Cart removeItem(Long cartId, Long cartItemId) {
        log.info("Removing cartItemId={} from cartId={}", cartItemId, cartId);

        Cart cart = cartRepo.findById(cartId)
                .orElseThrow(() -> {
                    log.error("Cart not found with ID={}", cartId);
                    return new ResourceNotFoundException("Cart not found with ID: " + cartId);
                });

        boolean removed = cart.getItems().removeIf(i -> i.getCartItemId().equals(cartItemId));
        if (!removed) {
            log.error("CartItem not found with ID={} in cartId={}", cartItemId, cartId);
            throw new ResourceNotFoundException("Cart item not found with ID: " + cartItemId);
        }

        log.info("Item removed successfully. cartItemId={}", cartItemId);
        return cartRepo.save(cart);
    }

    // Apply coupon
    public Cart applyCoupon(Long cartId, String couponCode) {
        log.info("Applying coupon '{}' to cartId={}", couponCode, cartId);

        Cart cart = cartRepo.findById(cartId)
                .orElseThrow(() -> {
                    log.error("Cart not found with ID={}", cartId);
                    return new ResourceNotFoundException("Cart not found with ID: " + cartId);
                });

        cart.setCouponCode(couponCode);
        log.info("Coupon '{}' applied to cartId={}", couponCode, cartId);
        return cartRepo.save(cart);
    }

    // Calculate and return CartResponse
    public CartResponse calculateCart(Long cartId, boolean isFirstTimeUser) {
        log.debug("Calculating cart summary for cartId={} isFirstTimeUser={}",
                cartId, isFirstTimeUser);

        Cart cart = cartRepo.findById(cartId)
                .orElseThrow(() -> {
                    log.error("Cart not found with ID={}", cartId);
                    return new ResourceNotFoundException("Cart not found with ID: " + cartId);
                });

        BigDecimal subtotal = cart.getItems().stream()
                .map(CartItem::getItemTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal discount = BigDecimal.ZERO;
        String couponCode = cart.getCouponCode();

        if (couponCode != null && !couponCode.isEmpty()) {
            Double couponDiscount = discountProperties.getCoupons().get(couponCode.toUpperCase());
            if (couponDiscount == null) {
                log.warn("Invalid coupon code '{}' for cartId={}", couponCode, cartId);
                throw new InvalidCouponException("Invalid coupon code: " + couponCode);
            }
            discount = subtotal.multiply(BigDecimal.valueOf(couponDiscount / 100));
            log.info("Coupon '{}' applied. Discount={}%", couponCode, couponDiscount);

        } else if (isFirstTimeUser) {
            discount = subtotal.multiply(
                    BigDecimal.valueOf(discountProperties.getFirstTimeUser() / 100));
            log.info("First-time user discount applied. Discount={}%",
                    discountProperties.getFirstTimeUser());
        }

        BigDecimal afterDiscount = subtotal.subtract(discount);
        BigDecimal sgst     = afterDiscount.multiply(BigDecimal.valueOf(sgstRate / 100));
        BigDecimal cgst     = afterDiscount.multiply(BigDecimal.valueOf(cgstRate / 100));
        BigDecimal delivery = subtotal.compareTo(BigDecimal.valueOf(freeDeliveryAbove)) >= 0
                ? BigDecimal.ZERO : BigDecimal.valueOf(deliveryCharge);
        BigDecimal total    = afterDiscount.add(sgst).add(cgst).add(delivery);

        log.debug("Cart summary — subtotal={} discount={} sgst={} cgst={} delivery={} total={}",
                subtotal, discount, sgst, cgst, delivery, total);

        return new CartResponse(
                cart.getCartId(), cart.getCustomerId(), cart.getRestaurantId(),
                cart.getItems(), cart.getCouponCode(),
                subtotal, discount, sgst, cgst, delivery,
                total.setScale(2, RoundingMode.HALF_UP)
        );
    }
}
