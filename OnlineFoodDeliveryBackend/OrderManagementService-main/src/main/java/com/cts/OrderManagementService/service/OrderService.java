package com.cts.OrderManagementService.service;

import com.cts.OrderManagementService.client.CustomerClient;
import com.cts.OrderManagementService.dto.CartResponse;
import com.cts.OrderManagementService.dto.CustomerResponse;
import com.cts.OrderManagementService.dto.InvoiceResponse;
import com.cts.OrderManagementService.dto.OrderResponse;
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
import com.cts.OrderManagementService.service.interfaces.OrderServiceInterf;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService implements OrderServiceInterf {

    private final OrderRepository orderRepo;
    private final CartRepository cartRepo;
    private final CartService cartService;
    private final CustomerClient customerClient;

    // Place Order from Cart
    public Order placeOrder(Long cartId, boolean isFirstTimeUser) {
        log.info("Placing order for cartId={} isFirstTimeUser={}", cartId, isFirstTimeUser);

        Cart cart = cartRepo.findById(cartId)
                .orElseThrow(() -> {
                    log.error("Cart not found with ID={}", cartId);
                    return new ResourceNotFoundException("Cart not found with ID: " + cartId);
                });

        if (!cart.isActive()) {
            log.warn("Attempt to order on inactive cartId={}", cartId);
            throw new CartAlreadyOrderedException("Cart " + cartId + " has already been ordered");
        }

        if (cart.getItems().isEmpty()) {
            log.warn("Attempt to order on empty cartId={}", cartId);
            throw new EmptyCartException("Cannot place order — cart " + cartId + " has no items");
        }

        CartResponse summary = cartService.calculateCart(cartId, isFirstTimeUser);

        // Fetch customer details to store name + address directly on the order
        String customerAddress = null;
        try {
            CustomerResponse customer = customerClient.getCustomerById(cart.getCustomerId());
            if (customer != null) {
                customerAddress = customer.getAddress();
            }
        } catch (Exception e) {
            log.warn("Could not fetch customer address for customerId={}: {}", cart.getCustomerId(), e.getMessage());
        }

        Order order = new Order();
        order.setCustomerId(cart.getCustomerId());
        order.setRestaurantId(cart.getRestaurantId());
        order.setSubtotal(summary.getSubtotal());
        order.setDiscountAmount(summary.getDiscountAmount());
        order.setSgst(summary.getSgst());
        order.setCgst(summary.getCgst());
        order.setDeliveryCharge(summary.getDeliveryCharge());
        order.setTotalAmount(summary.getTotalAmount());
        order.setCouponCode(cart.getCouponCode());
        order.setCartId(cart.getCartId());
        order.setDeliveryAddress(customerAddress);
        order.setStatus(OrderStatus.PENDING);

        cart.setActive(false);
        cartRepo.save(cart);

        Order saved = orderRepo.save(order);
        log.info("Order placed successfully. orderId={} customerId={} total={}",
                saved.getOrderId(), saved.getCustomerId(), saved.getTotalAmount());
        return saved;
    }

    // Update order status — must follow correct sequence
    public Order updateStatus(Long orderId, OrderStatus newStatus) {
        log.info("Updating status for orderId={} to {}", orderId, newStatus);

        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> {
                    log.error("Order not found with ID={}", orderId);
                    return new ResourceNotFoundException("Order not found with ID: " + orderId);
                });

        OrderStatus oldStatus = order.getStatus();
        validateStatusTransition(oldStatus, newStatus);

        order.setStatus(newStatus);
        order.setUpdatedAt(LocalDateTime.now());
        Order saved = orderRepo.save(order);

        log.info("Order status updated. orderId={} {} → {}", orderId, oldStatus, newStatus);
        return saved;
    }

    // Enforce status flow: PENDING → ACCEPTED → PREPARING → DELIVERED (or CANCELLED at any pre-delivery step)
    private void validateStatusTransition(OrderStatus current, OrderStatus next) {
        boolean valid = switch (current) {
            case PENDING   -> next == OrderStatus.ACCEPTED  || next == OrderStatus.CANCELLED;
            case ACCEPTED  -> next == OrderStatus.PREPARING || next == OrderStatus.CANCELLED;
            case PREPARING -> next == OrderStatus.DELIVERED || next == OrderStatus.CANCELLED;
            case PREPARED  -> next == OrderStatus.DELIVERED; // kept for backward-compat
            case DELIVERED, CANCELLED -> false;
        };

        if (!valid) {
            log.warn("Invalid status transition attempted: {} → {}", current, next);
            throw new InvalidOrderStatusException(
                    "Invalid status transition from " + current + " to " + next);
        }
    }

    // Get order by ID
    public Order getOrder(Long orderId) {
        log.debug("Fetching order with ID={}", orderId);
        return orderRepo.findById(orderId)
                .orElseThrow(() -> {
                    log.error("Order not found with ID={}", orderId);
                    return new ResourceNotFoundException("Order not found with ID: " + orderId);
                });
    }

    // Get all orders for a customer
    public List<Order> getOrdersByCustomer(String customerId) {
        log.debug("Fetching all orders for customerId={}", customerId);
        List<Order> orders = orderRepo.findByCustomerId(customerId);
        log.info("Found {} orders for customerId={}", orders.size(), customerId);
        return orders;
    }

    // Generate Invoice
    public InvoiceResponse getInvoice(Long orderId, Long cartId) {
        log.info("Generating invoice for orderId={} cartId={}", orderId, cartId);

        Order order = getOrder(orderId);
        Cart cart = cartRepo.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cart not found with ID: " + cartId));

        // Fetch customer name for invoice personalisation
        CustomerResponse customer = customerClient.getCustomerById(order.getCustomerId());
        String customerName = customer != null ? customer.getName() : "Customer";

        BigDecimal totalTax = order.getSgst().add(order.getCgst());

        return new InvoiceResponse(
                order.getOrderId(),
                order.getCustomerId(),
                order.getRestaurantId(),
                "Restaurant ID: " + order.getRestaurantId(), // placeholder until restaurant MS
                cart.getItems(),
                order.getSubtotal(),
                order.getDiscountAmount(),
                order.getSgst(),
                order.getCgst(),
                totalTax,
                order.getDeliveryCharge(),
                order.getTotalAmount(),
                order.getStatus(),
                order.getCreatedAt()
        );
    }

    // Convert Order entity to OrderResponse DTO
    private OrderResponse toResponse(Order order, String customerName) {
        return OrderResponse.builder()
                .orderId(order.getOrderId())
                .customerId(order.getCustomerId())
                .customerName(customerName)
                .restaurantId(order.getRestaurantId())
                .subtotal(order.getSubtotal())
                .discountAmount(order.getDiscountAmount())
                .sgst(order.getSgst())
                .cgst(order.getCgst())
                .deliveryCharge(order.getDeliveryCharge())
                .totalAmount(order.getTotalAmount())
                .couponCode(order.getCouponCode())
                .deliveryAddress(order.getDeliveryAddress())
                .pincode(order.getPincode())
                .status(order.getStatus())
                .rating(order.getRating())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }

    // Get ALL orders for admin — with resolved customer names
    public List<OrderResponse> getAllOrdersWithNames() {
        log.debug("Fetching all orders (admin) with customer names");
        return orderRepo.findAll().stream()
                .map(order -> {
                    String customerName = "Customer";
                    try {
                        CustomerResponse customer = customerClient.getCustomerById(order.getCustomerId());
                        if (customer != null && customer.getName() != null) {
                            customerName = customer.getName();
                        }
                    } catch (Exception e) {
                        log.warn("Could not fetch customer name for customerId={}: {}",
                                order.getCustomerId(), e.getMessage());
                    }
                    return toResponse(order, customerName);
                })
                .collect(Collectors.toList());
    }

    // Get ALL orders (Admin) — raw, kept for internal use
    public List<Order> getAllOrders() {
        log.debug("Fetching all orders (admin)");
        return orderRepo.findAll();
    }

    // Rate a delivered order (1–5 stars)
    public Order rateOrder(Long orderId, int rating) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5");
        }
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + orderId));
        order.setRating(rating);
        order.setUpdatedAt(LocalDateTime.now());
        return orderRepo.save(order);
    }

    // ── Controller-facing helpers that return OrderResponse directly ────────

    public OrderResponse placeOrderAsResponse(Long cartId, boolean isFirstTimeUser) {
        Order saved = placeOrder(cartId, isFirstTimeUser);
        String customerName = resolveCustomerName(saved.getCustomerId());
        return toResponse(saved, customerName);
    }

    public OrderResponse updateStatusAsResponse(Long orderId, OrderStatus newStatus) {
        Order saved = updateStatus(orderId, newStatus);
        String customerName = resolveCustomerName(saved.getCustomerId());
        return toResponse(saved, customerName);
    }

    public OrderResponse getOrderAsResponse(Long orderId) {
        Order order = getOrder(orderId);
        String customerName = resolveCustomerName(order.getCustomerId());
        return toResponse(order, customerName);
    }

    public List<OrderResponse> getOrdersByCustomerWithNames(String customerId) {
        return orderRepo.findByCustomerId(customerId).stream()
                .map(o -> toResponse(o, resolveCustomerName(o.getCustomerId())))
                .collect(Collectors.toList());
    }

    public OrderResponse rateOrderAsResponse(Long orderId, int rating) {
        Order saved = rateOrder(orderId, rating);
        String customerName = resolveCustomerName(saved.getCustomerId());
        return toResponse(saved, customerName);
    }

    private String resolveCustomerName(String customerId) {
        try {
            CustomerResponse c = customerClient.getCustomerById(customerId);
            return (c != null && c.getName() != null) ? c.getName() : "Customer";
        } catch (Exception e) {
            log.warn("Could not resolve customer name for customerId={}: {}", customerId, e.getMessage());
            return "Customer";
        }
    }

    /** Return the line-items for an order by looking up its associated cart */
    public List<CartItem> getOrderItems(Long orderId) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + orderId));
        if (order.getCartId() == null) {
            log.warn("No cartId stored for orderId={} — order may have been placed before this feature was added", orderId);
            return List.of();
        }
        Cart cart = cartRepo.findById(order.getCartId())
                .orElseThrow(() -> new ResourceNotFoundException("Cart not found for orderId: " + orderId));
        return cart.getItems();
    }

    // Permanently delete an order by ID
    public void deleteOrder(Long orderId) {
        log.info("Deleting order with ID={}", orderId);
        if (!orderRepo.existsById(orderId)) {
            throw new ResourceNotFoundException("Order not found with ID: " + orderId);
        }
        orderRepo.deleteById(orderId);
        log.info("Order deleted successfully. orderId={}", orderId);
    }

    // Get orders by Restaurant ID (raw — internal use)
    public List<Order> getOrdersByRestaurant(Long restaurantId) {
        log.debug("Fetching orders for restaurantId={}", restaurantId);
        return orderRepo.findByRestaurantId(restaurantId);
    }

    // Get orders for restaurant with resolved customer names — used by restaurant owner view
    public List<OrderResponse> getOrdersByRestaurantWithNames(Long restaurantId) {
        log.debug("Fetching orders with customer names for restaurantId={}", restaurantId);
        List<Order> orders = orderRepo.findByRestaurantId(restaurantId);
        return orders.stream()
                .map(order -> {
                    String customerName = "Customer";
                    try {
                        CustomerResponse customer = customerClient.getCustomerById(order.getCustomerId());
                        if (customer != null && customer.getName() != null) {
                            customerName = customer.getName();
                        }
                    } catch (Exception e) {
                        log.warn("Could not fetch customer name for customerId={}: {}",
                                order.getCustomerId(), e.getMessage());
                    }
                    return toResponse(order, customerName);
                })
                .collect(Collectors.toList());
    }
}