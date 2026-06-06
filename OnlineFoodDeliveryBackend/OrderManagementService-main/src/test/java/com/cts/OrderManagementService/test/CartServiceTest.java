package com.cts.OrderManagementService.test;

import com.cts.OrderManagementService.client.CustomerClient;
import com.cts.OrderManagementService.client.MenuClient;
import com.cts.OrderManagementService.config.AppDiscountProperties;
import com.cts.OrderManagementService.dto.CartItemRequest;
import com.cts.OrderManagementService.dto.CartResponse;
import com.cts.OrderManagementService.dto.CustomerResponse;
import com.cts.OrderManagementService.dto.MenuItemResponse;
import com.cts.OrderManagementService.exception.InvalidCouponException;
import com.cts.OrderManagementService.exception.InvalidQuantityException;
import com.cts.OrderManagementService.exception.ResourceNotFoundException;
import com.cts.OrderManagementService.model.Cart;
import com.cts.OrderManagementService.model.CartItem;
import com.cts.OrderManagementService.repository.CartItemRepository;
import com.cts.OrderManagementService.repository.CartRepository;
import com.cts.OrderManagementService.service.CartService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CartService Tests")
class CartServiceTest {

    @Mock private CartRepository cartRepo;
    @Mock private CartItemRepository itemRepo;
    @Mock private MenuClient menuClient;
    @Mock private CustomerClient customerClient;
    @Mock private AppDiscountProperties discountProperties;

    @InjectMocks
    private CartService cartService;

    private static final String CUSTOMER_ID   = "CUST-001";
    private static final Long   RESTAURANT_ID = 1L;
    private static final Long   CART_ID       = 100L;
    private static final Long   ITEM_ID       = 10L;
    private static final Long   CART_ITEM_ID  = 200L;

    @BeforeEach
    void injectValueFields() {
        // @Value fields cannot be injected by Mockito — use ReflectionTestUtils
        ReflectionTestUtils.setField(cartService, "sgstRate",          9.0);
        ReflectionTestUtils.setField(cartService, "cgstRate",          9.0);
        ReflectionTestUtils.setField(cartService, "freeDeliveryAbove", 300.0);
        ReflectionTestUtils.setField(cartService, "deliveryCharge",    40.0);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    // CustomerResponse(@AllArgsConstructor): customerId, name, email, phone, address, role
    private CustomerResponse buildCustomer() {
        return new CustomerResponse(CUSTOMER_ID, "Alice", "alice@email.com", "9999999999", "Chennai", "CUSTOMER");
    }

    // MenuItemResponse(@AllArgsConstructor): itemId, menuName, price, restaurantId, isVeg, available
    private MenuItemResponse buildMenuItem(Long restaurantId) {
        return new MenuItemResponse(ITEM_ID, "Burger", new BigDecimal("150.00"), restaurantId, true, true);
    }

    private Cart buildCart() {
        Cart cart = new Cart();
        cart.setCartId(CART_ID);
        cart.setCustomerId(CUSTOMER_ID);
        cart.setRestaurantId(RESTAURANT_ID);
        cart.setItems(new ArrayList<>());
        cart.setActive(true);
        return cart;
    }

    private CartItem buildCartItem(Cart cart) {
        CartItem item = new CartItem();
        item.setCartItemId(CART_ITEM_ID);
        item.setCart(cart);
        item.setItemId(ITEM_ID);
        item.setItemName("Burger");
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("150.00"));
        return item;
    }

    // CartItemRequest uses @Data (setters) — no all-args constructor with unitPrice
    private CartItemRequest buildRequest(Long itemId, int qty) {
        CartItemRequest req = new CartItemRequest();
        req.setItemId(itemId);
        req.setQuantity(qty);
        return req;
    }

    // =========================================================================
    // getOrCreateCart
    // =========================================================================

    @Nested
    @DisplayName("getOrCreateCart()")
    class GetOrCreateCartTests {

        @Test
        @DisplayName("should return existing active cart when found")
        void shouldReturnExistingCart() {
            Cart existing = buildCart();
            when(cartRepo.findByCustomerIdAndRestaurantIdAndIsActiveTrue(CUSTOMER_ID, RESTAURANT_ID))
                    .thenReturn(Optional.of(existing));

            Cart result = cartService.getOrCreateCart(CUSTOMER_ID, RESTAURANT_ID);

            assertThat(result).isSameAs(existing);
            verify(cartRepo, never()).save(any());
        }

        @Test
        @DisplayName("should create and save a new cart when none exists")
        void shouldCreateNewCart() {
            when(cartRepo.findByCustomerIdAndRestaurantIdAndIsActiveTrue(CUSTOMER_ID, RESTAURANT_ID))
                    .thenReturn(Optional.empty());
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.getOrCreateCart(CUSTOMER_ID, RESTAURANT_ID);

            assertThat(result.getCustomerId()).isEqualTo(CUSTOMER_ID);
            assertThat(result.getRestaurantId()).isEqualTo(RESTAURANT_ID);
            verify(cartRepo).save(any(Cart.class));
        }
    }

    // =========================================================================
    // addItem
    // =========================================================================

    @Nested
    @DisplayName("addItem()")
    class AddItemTests {

        @Test
        @DisplayName("should add a new item to an empty cart")
        void shouldAddNewItem() {
            Cart cart = buildCart();

            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(buildCustomer());
            when(menuClient.getMenuItemById(ITEM_ID)).thenReturn(buildMenuItem(RESTAURANT_ID));
            when(cartRepo.findByCustomerIdAndRestaurantIdAndIsActiveTrue(CUSTOMER_ID, RESTAURANT_ID))
                    .thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.addItem(CUSTOMER_ID, RESTAURANT_ID, buildRequest(ITEM_ID, 2));

            assertThat(result.getItems()).hasSize(1);
            CartItem added = result.getItems().getFirst();
            assertThat(added.getItemName()).isEqualTo("Burger");
            assertThat(added.getQuantity()).isEqualTo(2);
            assertThat(added.getUnitPrice()).isEqualByComparingTo("150.00");
        }

        @Test
        @DisplayName("should accumulate quantity when item already exists in cart")
        void shouldIncrementQuantity() {
            Cart cart = buildCart();
            CartItem existing = buildCartItem(cart);
            existing.setQuantity(1);
            cart.getItems().add(existing);

            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(buildCustomer());
            when(menuClient.getMenuItemById(ITEM_ID)).thenReturn(buildMenuItem(RESTAURANT_ID));
            when(cartRepo.findByCustomerIdAndRestaurantIdAndIsActiveTrue(CUSTOMER_ID, RESTAURANT_ID))
                    .thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.addItem(CUSTOMER_ID, RESTAURANT_ID, buildRequest(ITEM_ID, 3));

            assertThat(result.getItems()).hasSize(1);
            assertThat(result.getItems().getFirst().getQuantity()).isEqualTo(4); // 1 + 3
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when customer not found")
        void shouldThrow_whenCustomerNotFound() {
            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(null);

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> cartService.addItem(CUSTOMER_ID, RESTAURANT_ID, buildRequest(ITEM_ID, 1)));

            assertThat(ex.getMessage()).contains("Customer not found");
            verifyNoInteractions(menuClient, cartRepo);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when menu item not found")
        void shouldThrow_whenMenuItemNotFound() {
            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(buildCustomer());
            when(menuClient.getMenuItemById(ITEM_ID)).thenReturn(null);

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> cartService.addItem(CUSTOMER_ID, RESTAURANT_ID, buildRequest(ITEM_ID, 1)));

            assertThat(ex.getMessage()).contains("Menu item not found");
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when item belongs to different restaurant")
        void shouldThrow_whenWrongRestaurant() {
            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(buildCustomer());
            when(menuClient.getMenuItemById(ITEM_ID)).thenReturn(buildMenuItem(99L));

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> cartService.addItem(CUSTOMER_ID, RESTAURANT_ID, buildRequest(ITEM_ID, 1)));

            assertThat(ex.getMessage()).contains("does not belong to restaurant");
        }

        @Test
        @DisplayName("should always use price from MenuClient, not from request")
        void shouldUseMenuServicePrice() {
            Cart cart = buildCart();

            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(buildCustomer());
            when(menuClient.getMenuItemById(ITEM_ID)).thenReturn(buildMenuItem(RESTAURANT_ID));
            when(cartRepo.findByCustomerIdAndRestaurantIdAndIsActiveTrue(CUSTOMER_ID, RESTAURANT_ID))
                    .thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.addItem(CUSTOMER_ID, RESTAURANT_ID, buildRequest(ITEM_ID, 1));

            assertThat(result.getItems().getFirst().getUnitPrice()).isEqualByComparingTo("150.00");
        }
    }

    // =========================================================================
    // updateQuantity
    // =========================================================================

    @Nested
    @DisplayName("updateQuantity()")
    class UpdateQuantityTests {

        @Test
        @DisplayName("should update item quantity to new value")
        void shouldUpdateQuantity() {
            Cart cart = buildCart();
            cart.getItems().add(buildCartItem(cart));

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.updateQuantity(CART_ID, CART_ITEM_ID, 5);

            assertThat(result.getItems().getFirst().getQuantity()).isEqualTo(5);
        }

        @Test
        @DisplayName("should remove item when quantity is set to 0")
        void shouldRemoveItem_whenQuantityZero() {
            Cart cart = buildCart();
            cart.getItems().add(buildCartItem(cart));

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.updateQuantity(CART_ID, CART_ITEM_ID, 0);

            assertThat(result.getItems()).isEmpty();
            verify(itemRepo).deleteById(CART_ITEM_ID);
        }

        @Test
        @DisplayName("should throw InvalidQuantityException for negative quantity")
        void shouldThrow_whenNegativeQuantity() {
            InvalidQuantityException ex = assertThrows(InvalidQuantityException.class,
                    () -> cartService.updateQuantity(CART_ID, CART_ITEM_ID, -3));

            assertThat(ex.getMessage()).isEqualTo("Quantity cannot be negative");
            verifyNoInteractions(cartRepo);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart not found")
        void shouldThrow_whenCartNotFound() {
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> cartService.updateQuantity(CART_ID, CART_ITEM_ID, 2));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart item not found")
        void shouldThrow_whenCartItemNotFound() {
            Cart cart = buildCart(); // empty items
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));

            assertThrows(ResourceNotFoundException.class,
                    () -> cartService.updateQuantity(CART_ID, 999L, 2));
        }
    }

    // =========================================================================
    // removeItem
    // =========================================================================

    @Nested
    @DisplayName("removeItem()")
    class RemoveItemTests {

        @Test
        @DisplayName("should remove item from cart successfully")
        void shouldRemoveItem() {
            Cart cart = buildCart();
            cart.getItems().add(buildCartItem(cart));

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.removeItem(CART_ID, CART_ITEM_ID);

            assertThat(result.getItems()).isEmpty();
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart not found")
        void shouldThrow_whenCartNotFound() {
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> cartService.removeItem(CART_ID, CART_ITEM_ID));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when item not in cart")
        void shouldThrow_whenItemNotInCart() {
            Cart cart = buildCart(); // empty
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));

            assertThrows(ResourceNotFoundException.class,
                    () -> cartService.removeItem(CART_ID, CART_ITEM_ID));
        }
    }

    // =========================================================================
    // applyCoupon
    // =========================================================================

    @Nested
    @DisplayName("applyCoupon()")
    class ApplyCouponTests {

        @Test
        @DisplayName("should set coupon code on cart")
        void shouldApplyCoupon() {
            Cart cart = buildCart();
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(cartRepo.save(any(Cart.class))).thenAnswer(inv -> inv.getArgument(0));

            Cart result = cartService.applyCoupon(CART_ID, "FLAT50");

            assertThat(result.getCouponCode()).isEqualTo("FLAT50");
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart not found")
        void shouldThrow_whenCartNotFound() {
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> cartService.applyCoupon(CART_ID, "FLAT50"));
        }
    }

    // =========================================================================
    // calculateCart
    // =========================================================================

    @Nested
    @DisplayName("calculateCart()")
    class CalculateCartTests {

        private Cart cartWithItem(BigDecimal unitPrice, int qty) {
            Cart cart = buildCart();
            CartItem item = new CartItem();
            item.setCartItemId(CART_ITEM_ID);
            item.setCart(cart);
            item.setItemId(ITEM_ID);
            item.setItemName("Burger");
            item.setQuantity(qty);
            item.setUnitPrice(unitPrice);
            cart.getItems().add(item);
            return cart;
        }

        @Test
        @DisplayName("should apply delivery charge when subtotal is below threshold (₹300)")
        void shouldApplyDeliveryCharge() {
            // subtotal = 150 → below 300 → delivery = 40
            when(cartRepo.findById(CART_ID))
                    .thenReturn(Optional.of(cartWithItem(new BigDecimal("150.00"), 1)));

            CartResponse resp = cartService.calculateCart(CART_ID, false);

            assertThat(resp.getDeliveryCharge()).isEqualByComparingTo("40.00");
        }

        @Test
        @DisplayName("should waive delivery charge when subtotal meets free-delivery threshold")
        void shouldWaiveDelivery() {
            // subtotal = 350 → above 300 → delivery = 0
            when(cartRepo.findById(CART_ID))
                    .thenReturn(Optional.of(cartWithItem(new BigDecimal("350.00"), 1)));

            CartResponse resp = cartService.calculateCart(CART_ID, false);

            assertThat(resp.getDeliveryCharge()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("should apply SGST and CGST at 9% each on after-discount amount")
        void shouldApplyTaxes() {
            // subtotal = 200, no discount → SGST = 18, CGST = 18
            when(cartRepo.findById(CART_ID))
                    .thenReturn(Optional.of(cartWithItem(new BigDecimal("200.00"), 1)));

            CartResponse resp = cartService.calculateCart(CART_ID, false);

            assertThat(resp.getSgst()).isEqualByComparingTo("18.00");
            assertThat(resp.getCgst()).isEqualByComparingTo("18.00");
        }

        @Test
        @DisplayName("should apply first-time user discount when no coupon is present")
        void shouldApplyFirstTimeDiscount() {
            // 10% of 200 = 20 discount
            when(discountProperties.getFirstTimeUser()).thenReturn(10.0);
            when(cartRepo.findById(CART_ID))
                    .thenReturn(Optional.of(cartWithItem(new BigDecimal("200.00"), 1)));

            CartResponse resp = cartService.calculateCart(CART_ID, true);

            assertThat(resp.getDiscountAmount()).isEqualByComparingTo("20.00");
        }

        @Test
        @DisplayName("should prefer coupon discount over first-time user discount")
        void shouldPreferCoupon() {
            // 50% of 200 = 100 discount
            when(discountProperties.getCoupons()).thenReturn(Map.of("FLAT50", 50.0));
            Cart cart = cartWithItem(new BigDecimal("200.00"), 1);
            cart.setCouponCode("FLAT50");
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));

            CartResponse resp = cartService.calculateCart(CART_ID, true); // first-time ignored

            assertThat(resp.getDiscountAmount()).isEqualByComparingTo("100.00");
        }

        @Test
        @DisplayName("should throw InvalidCouponException for unknown coupon code")
        void shouldThrow_forInvalidCoupon() {
            when(discountProperties.getCoupons()).thenReturn(Map.of("FLAT50", 50.0));
            Cart cart = cartWithItem(new BigDecimal("200.00"), 1);
            cart.setCouponCode("FAKECODE");
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));

            InvalidCouponException ex = assertThrows(InvalidCouponException.class,
                    () -> cartService.calculateCart(CART_ID, false));

            assertThat(ex.getMessage()).contains("Invalid coupon code");
        }

        @Test
        @DisplayName("should compute correct grand total")
        void shouldComputeCorrectTotal() {
            // subtotal=200, no discount, SGST=18, CGST=18, delivery=40 → total=276
            when(cartRepo.findById(CART_ID))
                    .thenReturn(Optional.of(cartWithItem(new BigDecimal("200.00"), 1)));

            CartResponse resp = cartService.calculateCart(CART_ID, false);

            assertThat(resp.getTotalAmount()).isEqualByComparingTo("276.00");
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart not found")
        void shouldThrow_whenCartNotFound() {
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> cartService.calculateCart(CART_ID, false));
        }
    }
}