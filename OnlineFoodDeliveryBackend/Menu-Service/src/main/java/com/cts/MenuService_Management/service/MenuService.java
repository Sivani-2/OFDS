package com.cts.MenuService_Management.service;


import com.cts.MenuService_Management.dto.MenuRequestDTO;
import com.cts.MenuService_Management.dto.MenuResponseDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface MenuService {

    // ── Restaurant (Owner) operations ──────────────────────
    MenuResponseDTO addMenuItem(Long restaurantId, MenuRequestDTO request);
    Page<MenuResponseDTO> getMenuByRestaurant(Long restaurantId, Pageable pageable);
    MenuResponseDTO updateMenuItem(Long restaurantId, Long itemId, MenuRequestDTO request);
    void deleteMenuItem(Long restaurantId, Long itemId);

    // ── Customer operations ────────────────────────────────
    MenuResponseDTO getMenuItemById(Long itemId);
    List<MenuResponseDTO> getMenuByPincode(String pincode);
    List<MenuResponseDTO> searchByName(String name);
    List<MenuResponseDTO> filterMenu(Double minPrice, Double maxPrice,
                                     Boolean isVeg, String cuisineType,
                                     Boolean available, String pincode);

    // ── Smart features ─────────────────────────────────────
    MenuResponseDTO updateAvailability(Long itemId, boolean status);
    List<MenuResponseDTO> getAllAvailable();
    List<MenuResponseDTO> getPopularItems();

    // ── Pagination ─────────────────────────────────────────
    Page<MenuResponseDTO> getAllMenuPaged(Pageable pageable);
}