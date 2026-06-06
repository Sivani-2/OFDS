package com.cts.MenuService_Management.repository;


import com.cts.MenuService_Management.entity.MenuItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MenuItemRepository extends
        JpaRepository<MenuItem, Long>,
        JpaSpecificationExecutor<MenuItem> {   // enables dynamic filtering


    Page<MenuItem> findByRestaurantIdAndDeletedFalse(Long restaurantId, Pageable pageable);


    List<MenuItem> findByPincodeAndDeletedFalse(String pincode);

    // Single non-deleted item by id
    Optional<MenuItem> findByItemIdAndDeletedFalse(Long itemId);

    // Available + non-deleted items globally
    List<MenuItem> findByAvailableTrueAndDeletedFalse();

    // Search by name (case-insensitive, partial match)
    List<MenuItem> findByNameContainingIgnoreCaseAndDeletedFalse(String name);

    // Popular items — most expensive as proxy for "featured" (can replace with order count later)
    @Query("SELECT m FROM MenuItem m WHERE m.deleted = false AND m.available = true ORDER BY m.price DESC")
    List<MenuItem> findPopularItems(Pageable pageable);
}