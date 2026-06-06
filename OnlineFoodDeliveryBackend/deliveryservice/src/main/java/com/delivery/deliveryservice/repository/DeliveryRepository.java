package com.delivery.deliveryservice.repository;

import com.delivery.deliveryservice.entity.Delivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DeliveryRepository extends JpaRepository<Delivery, Long> {
    Optional<Delivery> findByOrderId(Long orderId);
    boolean existsByOrderId(Long orderId);
    java.util.List<Delivery> findByAgentId(String agentId);
}