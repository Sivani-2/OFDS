package com.cts.OrderManagementService.test;

import com.cts.OrderManagementService.client.CustomerClient;
import com.cts.OrderManagementService.dto.CartResponse;
import com.cts.OrderManagementService.dto.CustomerResponse;
import com.cts.OrderManagementService.dto.InvoiceResponse;
import com.cts.OrderManagementService.exception.CartAlreadyOrderedException;
import com.cts.OrderManagementService.exception.EmptyCartException;
import com.cts.OrderManagementService.exception.InvalidOrderStatusException;
import com.cts.OrderManagementService.exception.ResourceNotFoundException;
import com.cts.OrderManagementService.model.Cart;
import com.cts.OrderManagementService.model.CartItem;
import com.cts.OrderManagementService.model.Order;
import com.cts.OrderManagementService.model.enums.OrderStatus;
import com.cts.OrderManagementService.repository.CartRepository;
import com.cts.OrderManagementService.repository.OrderRepository;
import com.cts.OrderManagementService.service.CartService;
import com.cts.OrderManagementService.service.OrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderService Tests")
class OrderServiceTest {

    @Mock private OrderRepository orderRepo;
    @Mock private CartRepository cartRepo;
    @Mock private CartService cartService;
    @Mock private CustomerClient customerClient;

    @InjectMocks
    private OrderService orderService;

    private static final String CUSTOMER_ID   = "CUST-001";
    private static final Long   RESTAURANT_ID = 1L;
    private static final Long   CART_ID       = 100L;
    private static final Long   ORDER_ID      = 200L;

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Cart buildActiveCart() {
        Cart cart = new Cart();
        cart.setCartId(CART_ID);
        cart.setCustomerId(CUSTOMER_ID);
        cart.setRestaurantId(RESTAURANT_ID);
        cart.setActive(true);

        CartItem item = new CartItem();
        item.setCartItemId(1L);
        item.setItemId(10L);
        item.setItemName("Burger");
        item.setQuantity(2);
        item.setUnitPrice(new BigDecimal("150.00"));
        item.setCart(cart);

        cart.setItems(new ArrayList<>(List.of(item)));
        return cart;
    }

    // CartResponse(@AllArgsConstructor): cartId, customerId, restaurantId, items,
    //   couponCode, subtotal, discountAmount, sgst, cgst, deliveryCharge, totalAmount
    private CartResponse buildCartSummary() {
        return new CartResponse(
                CART_ID, CUSTOMER_ID, RESTAURANT_ID,
                List.of(),
                null,
                new BigDecimal("300.00"),   // subtotal
                new BigDecimal("30.00"),    // discount
                new BigDecimal("24.30"),    // sgst
                new BigDecimal("24.30"),    // cgst
                BigDecimal.ZERO,            // delivery
                new BigDecimal("318.60")    // total
        );
    }

    private Order buildOrder(OrderStatus status) {
        Order order = new Order();
        order.setOrderId(ORDER_ID);
        order.setCustomerId(CUSTOMER_ID);
        order.setRestaurantId(RESTAURANT_ID);
        order.setStatus(status);
        order.setSubtotal(new BigDecimal("300.00"));
        order.setDiscountAmount(new BigDecimal("30.00"));
        order.setSgst(new BigDecimal("24.30"));
        order.setCgst(new BigDecimal("24.30"));
        order.setDeliveryCharge(BigDecimal.ZERO);
        order.setTotalAmount(new BigDecimal("318.60"));
        order.setCreatedAt(LocalDateTime.now());
        return order;
    }

    // CustomerResponse(@AllArgsConstructor): customerId, name, email, phone, address, role
    private CustomerResponse buildCustomer() {
        return new CustomerResponse(CUSTOMER_ID, "Alice", "alice@email.com", "9999999999", "Chennai", "CUSTOMER");
    }

    // =========================================================================
    // placeOrder
    // =========================================================================

    @Nested
    @DisplayName("placeOrder()")
    class PlaceOrderTests {

        @Test
        @DisplayName("should place order successfully and deactivate cart")
        void shouldPlaceOrderAndDeactivateCart() {
            Cart cart = buildActiveCart();
            CartResponse summary = buildCartSummary();

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(orderRepo.findByCustomerId(CUSTOMER_ID)).thenReturn(List.of());
            when(cartService.calculateCart(eq(CART_ID), eq(true))).thenReturn(summary);
            when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.placeOrder(CART_ID, false);

            assertThat(result.getCustomerId()).isEqualTo(CUSTOMER_ID);
            assertThat(result.getRestaurantId()).isEqualTo(RESTAURANT_ID);
            assertThat(result.getStatus()).isEqualTo(OrderStatus.PENDING);
            assertThat(result.getTotalAmount()).isEqualByComparingTo("318.60");
            assertThat(cart.isActive()).isFalse();
            verify(cartRepo).save(cart);
        }

        @Test
        @DisplayName("should detect first-time user from order history, overriding request param")
        void shouldDetectFirstTimeUser_fromOrderHistory() {
            Cart cart = buildActiveCart();

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(orderRepo.findByCustomerId(CUSTOMER_ID)).thenReturn(List.of()); // no prior orders
            when(cartService.calculateCart(eq(CART_ID), eq(true))).thenReturn(buildCartSummary());
            when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            // Pass false, but service should override to true since no prior orders exist
            orderService.placeOrder(CART_ID, false);

            verify(cartService).calculateCart(CART_ID, true);
        }

        @Test
        @DisplayName("should treat user as returning when prior orders exist")
        void shouldDetectReturningUser_fromOrderHistory() {
            Cart cart = buildActiveCart();

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(orderRepo.findByCustomerId(CUSTOMER_ID)).thenReturn(List.of(buildOrder(OrderStatus.DELIVERED)));
            when(cartService.calculateCart(eq(CART_ID), eq(false))).thenReturn(buildCartSummary());
            when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            // Pass true, but service should override to false since prior orders exist
            orderService.placeOrder(CART_ID, true);

            verify(cartService).calculateCart(CART_ID, false);
        }

        @Test
        @DisplayName("should copy all financial fields from CartResponse into Order")
        void shouldCopyAllFinancialFields() {
            Cart cart = buildActiveCart();

            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(orderRepo.findByCustomerId(CUSTOMER_ID)).thenReturn(List.of());
            when(cartService.calculateCart(any(), anyBoolean())).thenReturn(buildCartSummary());
            when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
            orderService.placeOrder(CART_ID, false);
            verify(orderRepo).save(captor.capture());

            Order saved = captor.getValue();
            assertThat(saved.getSubtotal()).isEqualByComparingTo("300.00");
            assertThat(saved.getDiscountAmount()).isEqualByComparingTo("30.00");
            assertThat(saved.getSgst()).isEqualByComparingTo("24.30");
            assertThat(saved.getCgst()).isEqualByComparingTo("24.30");
            assertThat(saved.getDeliveryCharge()).isEqualByComparingTo("0.00");
            assertThat(saved.getTotalAmount()).isEqualByComparingTo("318.60");
        }

        @Test
        @DisplayName("should throw CartAlreadyOrderedException when cart is inactive")
        void shouldThrow_whenCartInactive() {
            Cart cart = buildActiveCart();
            cart.setActive(false);
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));

            CartAlreadyOrderedException ex = assertThrows(CartAlreadyOrderedException.class,
                    () -> orderService.placeOrder(CART_ID, false));

            assertThat(ex.getMessage()).contains(String.valueOf(CART_ID));
            verifyNoInteractions(cartService, orderRepo);
        }

        @Test
        @DisplayName("should throw EmptyCartException when cart has no items")
        void shouldThrow_whenCartEmpty() {
            Cart cart = buildActiveCart();
            cart.setItems(new ArrayList<>());
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));

            EmptyCartException ex = assertThrows(EmptyCartException.class,
                    () -> orderService.placeOrder(CART_ID, false));

            assertThat(ex.getMessage()).contains(String.valueOf(CART_ID));
            verifyNoInteractions(cartService, orderRepo);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart not found")
        void shouldThrow_whenCartNotFound() {
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> orderService.placeOrder(CART_ID, false));
        }
    }

    // =========================================================================
    // updateStatus
    // =========================================================================

    @Nested
    @DisplayName("updateStatus()")
    class UpdateStatusTests {

        @ParameterizedTest(name = "{0} → {1} should succeed")
        @CsvSource({
                "PENDING,   ACCEPTED",
                "PENDING,   CANCELLED",
                "ACCEPTED,  PREPARING",
                "ACCEPTED,  CANCELLED",
                "PREPARING, DELIVERED"
        })
        @DisplayName("should allow all valid status transitions")
        void shouldAllowValidTransitions(OrderStatus from, OrderStatus to) {
            Order order = buildOrder(from);
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(order));
            when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.updateStatus(ORDER_ID, to);

            assertThat(result.getStatus()).isEqualTo(to);
        }

        @ParameterizedTest(name = "{0} → {1} should throw")
        @CsvSource({
                "DELIVERED, PENDING",
                "DELIVERED, ACCEPTED",
                "CANCELLED, ACCEPTED",
                "CANCELLED, PREPARING",
                "PENDING,   PREPARING",
                "PENDING,   DELIVERED",
                "PREPARING, PENDING",
                "PREPARING, ACCEPTED"
        })
        @DisplayName("should reject all invalid status transitions")
        void shouldRejectInvalidTransitions(OrderStatus from, OrderStatus to) {
            Order order = buildOrder(from);
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(order));

            InvalidOrderStatusException ex = assertThrows(InvalidOrderStatusException.class,
                    () -> orderService.updateStatus(ORDER_ID, to));

            assertThat(ex.getMessage()).contains(from.name()).contains(to.name());
        }

        @Test
        @DisplayName("should set updatedAt timestamp on successful transition")
        void shouldSetUpdatedAt() {
            Order order = buildOrder(OrderStatus.PENDING);
            order.setUpdatedAt(null);
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(order));
            when(orderRepo.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

            Order result = orderService.updateStatus(ORDER_ID, OrderStatus.ACCEPTED);

            assertThat(result.getUpdatedAt()).isNotNull();
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when order not found")
        void shouldThrow_whenOrderNotFound() {
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> orderService.updateStatus(ORDER_ID, OrderStatus.ACCEPTED));
        }
    }

    // =========================================================================
    // getOrder
    // =========================================================================

    @Nested
    @DisplayName("getOrder()")
    class GetOrderTests {

        @Test
        @DisplayName("should return order when found")
        void shouldReturnOrder() {
            Order order = buildOrder(OrderStatus.PENDING);
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(order));

            Order result = orderService.getOrder(ORDER_ID);

            assertThat(result.getOrderId()).isEqualTo(ORDER_ID);
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when order not found")
        void shouldThrow_whenNotFound() {
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.empty());

            ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                    () -> orderService.getOrder(ORDER_ID));

            assertThat(ex.getMessage()).contains(String.valueOf(ORDER_ID));
        }
    }

    // =========================================================================
    // getOrdersByCustomer
    // =========================================================================

    @Nested
    @DisplayName("getOrdersByCustomer()")
    class GetOrdersByCustomerTests {

        @Test
        @DisplayName("should return all orders for a customer")
        void shouldReturnOrders() {
            List<Order> orders = List.of(buildOrder(OrderStatus.DELIVERED), buildOrder(OrderStatus.PENDING));
            when(orderRepo.findByCustomerId(CUSTOMER_ID)).thenReturn(orders);

            List<Order> result = orderService.getOrdersByCustomer(CUSTOMER_ID);

            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("should return empty list when customer has no orders")
        void shouldReturnEmpty_whenNoOrders() {
            when(orderRepo.findByCustomerId(CUSTOMER_ID)).thenReturn(List.of());

            List<Order> result = orderService.getOrdersByCustomer(CUSTOMER_ID);

            assertThat(result).isEmpty();
        }
    }

    // =========================================================================
    // getInvoice
    // =========================================================================

    @Nested
    @DisplayName("getInvoice()")
    class GetInvoiceTests {

        @Test
        @DisplayName("should return invoice with correct totals")
        void shouldReturnInvoice() {
            Order order = buildOrder(OrderStatus.DELIVERED);
            Cart cart = buildActiveCart();

            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(order));
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(buildCustomer());

            InvoiceResponse invoice = orderService.getInvoice(ORDER_ID, CART_ID);

            assertThat(invoice.getOrderId()).isEqualTo(ORDER_ID);
            assertThat(invoice.getCustomerId()).isEqualTo(CUSTOMER_ID);
            assertThat(invoice.getGrandTotal()).isEqualByComparingTo("318.60");
            // totalTax = sgst + cgst = 24.30 + 24.30 = 48.60
            assertThat(invoice.getTotalTax()).isEqualByComparingTo("48.60");
        }

        @Test
        @DisplayName("should not throw when customer lookup returns null")
        void shouldHandleNullCustomer() {
            Order order = buildOrder(OrderStatus.DELIVERED);
            Cart cart = buildActiveCart();

            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(order));
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.of(cart));
            when(customerClient.getCustomerById(CUSTOMER_ID)).thenReturn(null);

            InvoiceResponse invoice = orderService.getInvoice(ORDER_ID, CART_ID);

            assertThat(invoice).isNotNull();
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when order not found")
        void shouldThrow_whenOrderNotFound() {
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> orderService.getInvoice(ORDER_ID, CART_ID));
        }

        @Test
        @DisplayName("should throw ResourceNotFoundException when cart not found")
        void shouldThrow_whenCartNotFound() {
            when(orderRepo.findById(ORDER_ID)).thenReturn(Optional.of(buildOrder(OrderStatus.DELIVERED)));
            when(cartRepo.findById(CART_ID)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> orderService.getInvoice(ORDER_ID, CART_ID));
        }
    }
}