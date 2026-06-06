package com.cts.MenuService_Management.controller;

import com.cts.MenuService_Management.dto.RestaurantRequest;
import com.cts.MenuService_Management.dto.RestaurantResponse;
import com.cts.MenuService_Management.service.RestaurantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/restaurants")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Restaurant", description = "Restaurant registration and approval APIs")
public class RestaurantController {

    private final RestaurantService restaurantService;

    @Operation(summary = "Get all approved restaurants")
    @GetMapping
    public ResponseEntity<List<RestaurantResponse>> getAllRestaurants() {
        log.info("GET /api/v1/restaurants");
        return ResponseEntity.ok(restaurantService.getAllApproved());
    }

    @Operation(summary = "Get restaurant by ID")
    @GetMapping("/{id}")
    public ResponseEntity<RestaurantResponse> getById(@PathVariable Long id) {
        log.info("GET /api/v1/restaurants/{}", id);
        return ResponseEntity.ok(restaurantService.getById(id));
    }

    @Operation(summary = "Search restaurants by pincode")
    @GetMapping("/search")
    public ResponseEntity<List<RestaurantResponse>> searchByPincode(@RequestParam String pincode) {
        log.info("GET /api/v1/restaurants/search?pincode={}", pincode);
        return ResponseEntity.ok(restaurantService.getByPincode(pincode));
    }

    @Operation(summary = "Get my restaurant by ownerId")
    @GetMapping("/my")
    public ResponseEntity<RestaurantResponse> getMyRestaurant(@RequestParam String ownerId) {
        log.info("GET /api/v1/restaurants/my?ownerId={}", ownerId);
        return ResponseEntity.ok(restaurantService.getMyRestaurant(ownerId));
    }

    @Operation(summary = "[Admin] Get all pending (unapproved) restaurants")
    @GetMapping("/pending")
    public ResponseEntity<List<RestaurantResponse>> getPending() {
        log.info("GET /api/v1/restaurants/pending");
        return ResponseEntity.ok(restaurantService.getPending());
    }

    @Operation(summary = "Register a new restaurant")
    @PostMapping
    public ResponseEntity<RestaurantResponse> create(@RequestBody RestaurantRequest request) {
        log.info("POST /api/v1/restaurants — name={}, ownerId={}", request.getName(), request.getOwnerId());
        return ResponseEntity.status(HttpStatus.CREATED).body(restaurantService.create(request));
    }

    @Operation(summary = "Update restaurant details")
    @PutMapping("/{id}")
    public ResponseEntity<RestaurantResponse> update(
            @PathVariable Long id,
            @RequestBody RestaurantRequest request) {
        log.info("PUT /api/v1/restaurants/{}", id);
        return ResponseEntity.ok(restaurantService.update(id, request));
    }

    @Operation(summary = "[Admin] Approve a restaurant")
    @PutMapping("/{id}/approve")
    public ResponseEntity<RestaurantResponse> approve(@PathVariable Long id) {
        log.info("PUT /api/v1/restaurants/{}/approve", id);
        return ResponseEntity.ok(restaurantService.approve(id));
    }

    @Operation(summary = "Rate a restaurant")
    @PostMapping("/{id}/rate")
    public ResponseEntity<Void> rate(
            @PathVariable Long id,
            @RequestBody Map<String, Integer> body) {
        log.info("POST /api/v1/restaurants/{}/rate", id);
        restaurantService.rate(id, body.getOrDefault("rating", 0));
        return ResponseEntity.noContent().build();
    }
}
