package com.cts.OrderManagementService.service.interfaces;

import com.cts.OrderManagementService.dto.InvoiceResponse;
import com.cts.OrderManagementService.model.Order;
import com.cts.OrderManagementService.model.enums.OrderStatus;

import java.util.List;

public interface OrderServiceInterf {
    Order placeOrder(Long cartId, boolean isFirstTimeUser);
    Order updateStatus(Long orderId, OrderStatus newStatus);
    Order getOrder(Long orderId);
    List<Order> getOrdersByCustomer(String customerId);
    InvoiceResponse getInvoice(Long orderId, Long cartId);
    List<Order> getAllOrders();
    List<Order> getOrdersByRestaurant(Long restaurantId);


}
