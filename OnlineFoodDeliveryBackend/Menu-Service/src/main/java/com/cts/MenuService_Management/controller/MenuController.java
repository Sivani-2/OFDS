package com.cts.MenuService_Management.controller;


import com.cts.MenuService_Management.dto.MenuRequestDTO;
import com.cts.MenuService_Management.dto.MenuResponseDTO;
import com.cts.MenuService_Management.service.MenuService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Menu Service", description = "APIs for managing restaurant menu items")
public class MenuController {

    private final MenuService menuService;

    @Operation(summary = "Add a new menu item for a restaurant")
    @PostMapping("/restaurants/{restaurantId}/menu")
    public ResponseEntity<MenuResponseDTO> addMenuItem(
            @PathVariable Long restaurantId,
            @Valid @RequestBody MenuRequestDTO request) {

        log.info("POST /restaurants/{}/menu", restaurantId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(menuService.addMenuItem(restaurantId, request));
    }

    @Operation(summary = "Get all menu items for a restaurant (paginated)")
    @GetMapping("/restaurants/{restaurantId}/menu")
    public ResponseEntity<Page<MenuResponseDTO>> getMenuByRestaurant(
            @PathVariable Long restaurantId,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "itemId,asc") String[] sort) {

        log.info("GET /restaurants/{}/menu", restaurantId);
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        return ResponseEntity.ok(menuService.getMenuByRestaurant(restaurantId, pageable));
    }

    @Operation(summary = "Update a menu item")
    @PutMapping("/restaurants/{restaurantId}/menu/{itemId}")
    public ResponseEntity<MenuResponseDTO> updateMenuItem(
            @PathVariable Long restaurantId,
            @PathVariable Long itemId,
            @Valid @RequestBody MenuRequestDTO request) {

        log.info("PUT /restaurants/{}/menu/{}", restaurantId, itemId);
        return ResponseEntity.ok(menuService.updateMenuItem(restaurantId, itemId, request));
    }

    @Operation(summary = "Soft-delete a menu item")
    @DeleteMapping("/restaurants/{restaurantId}/menu/{itemId}")
    public ResponseEntity<String> deleteMenuItem(
            @PathVariable Long restaurantId,
            @PathVariable Long itemId) {

        log.info("DELETE /restaurants/{}/menu/{}", restaurantId, itemId);
        menuService.deleteMenuItem(restaurantId, itemId);
        return ResponseEntity.ok("Menu item " + itemId + " deleted successfully.");
    }


    @Operation(summary = "Get a menu item by its ID")
    @GetMapping("/menu/{itemId}")
    public ResponseEntity<MenuResponseDTO> getMenuItemById(@PathVariable Long itemId) {
        log.info("GET /menu/{}", itemId);
        return ResponseEntity.ok(menuService.getMenuItemById(itemId));
    }

    @Operation(summary = "Get all menu items for a pincode")
    @GetMapping("/menu/pincode/{pincode}")
    public ResponseEntity<List<MenuResponseDTO>> getMenuByPincode(
            @PathVariable String pincode) {

        log.info("GET /menu/pincode/{}", pincode);
        return ResponseEntity.ok(menuService.getMenuByPincode(pincode));
    }

    @Operation(summary = "Get nearby menu items by pincode (query param)")
    @GetMapping("/menu/nearby")
    public ResponseEntity<List<MenuResponseDTO>> getNearby(
            @RequestParam String pincode) {

        log.info("GET /menu/nearby?pincode={}", pincode);
        return ResponseEntity.ok(menuService.getMenuByPincode(pincode));
    }

    @Operation(summary = "Search menu items by name")
    @GetMapping("/menu/search")
    public ResponseEntity<List<MenuResponseDTO>> searchByName(
            @RequestParam String name) {

        log.info("GET /menu/search?name={}", name);
        return ResponseEntity.ok(menuService.searchByName(name));
    }

    @Operation(summary = "Filter menu items by price, veg, cuisine, availability, pincode")
    @GetMapping("/menu/filter")
    public ResponseEntity<List<MenuResponseDTO>> filterMenu(
            @RequestParam(required = false) Double minPrice,
            @RequestParam(required = false) Double maxPrice,
            @RequestParam(required = false) Boolean isVeg,
            @RequestParam(required = false) String cuisineType,
            @RequestParam(required = false) Boolean available,
            @RequestParam(required = false) String pincode) {

        log.info("GET /menu/filter");
        return ResponseEntity.ok(
                menuService.filterMenu(minPrice, maxPrice, isVeg, cuisineType, available, pincode)
        );
    }


    @Operation(summary = "Toggle availability of a menu item")
    @PutMapping("/menu/{itemId}/availability")
    public ResponseEntity<MenuResponseDTO> updateAvailability(
            @PathVariable Long itemId,
            @RequestParam boolean status) {

        log.info("PUT /menu/{}/availability?status={}", itemId, status);
        return ResponseEntity.ok(menuService.updateAvailability(itemId, status));
    }

    @Operation(summary = "Get all currently available menu items")
    @GetMapping("/menu/available")
    public ResponseEntity<List<MenuResponseDTO>> getAllAvailable() {
        log.info("GET /menu/available");
        return ResponseEntity.ok(menuService.getAllAvailable());
    }

    @Operation(summary = "Get top 10 popular menu items")
    @GetMapping("/menu/popular")
    public ResponseEntity<List<MenuResponseDTO>> getPopularItems() {
        log.info("GET /menu/popular");
        return ResponseEntity.ok(menuService.getPopularItems());
    }

    @Operation(summary = "Get all menu items with pagination and sorting")
    @GetMapping("/menu")
    public ResponseEntity<Page<MenuResponseDTO>> getAllMenuPaged(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "itemId,asc") String[] sort) {

        log.info("GET /menu?page={}&size={}", page, size);
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        return ResponseEntity.ok(menuService.getAllMenuPaged(pageable));
    }


    private Sort parseSort(String[] sort) {
        if (sort.length == 2) {
            return Sort.by(Sort.Direction.fromString(sort[1]), sort[0]);
        }
        return Sort.by(Sort.Direction.ASC, sort[0]);
    }
}

