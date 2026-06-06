package com.delivery.deliveryservice.repository;


import com.delivery.deliveryservice.entity.OtpEntity;
//import com.delivery.deliveryservice.service.entity.OtpEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OtpRepository extends JpaRepository<OtpEntity, Long> {
    Optional<OtpEntity> findTopByOrderIdOrderByOtpIdDesc(Long orderId);
}