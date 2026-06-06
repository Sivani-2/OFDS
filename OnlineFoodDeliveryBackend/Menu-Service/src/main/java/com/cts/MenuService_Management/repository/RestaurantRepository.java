package com.cts.MenuService_Management.repository;

import com.cts.MenuService_Management.entity.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    List<Restaurant> findByApprovedTrueAndActiveTrue();

    List<Restaurant> findByApprovedFalse();

    List<Restaurant> findByPincodeAndApprovedTrueAndActiveTrue(String pincode);

    Optional<Restaurant> findByOwnerIdAndActiveTrue(String ownerId);
}
