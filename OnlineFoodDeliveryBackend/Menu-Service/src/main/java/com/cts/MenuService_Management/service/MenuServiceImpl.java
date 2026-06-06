package com.cts.MenuService_Management.service;


import com.cts.MenuService_Management.dto.MenuRequestDTO;
import com.cts.MenuService_Management.dto.MenuResponseDTO;
import com.cts.MenuService_Management.entity.MenuItem;
import com.cts.MenuService_Management.exception.BadRequestException;
import com.cts.MenuService_Management.exception.ResourceNotFoundException;
import com.cts.MenuService_Management.repository.MenuItemRepository;
import com.cts.MenuService_Management.repository.MenuItemSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class MenuServiceImpl implements MenuService {

    private final MenuItemRepository repo;


    @Override
    public MenuResponseDTO addMenuItem(Long restaurantId, MenuRequestDTO req) {
        log.info("Adding menu item for restaurantId={}", restaurantId);

        if (!restaurantId.equals(req.getRestaurantId())) {
            throw new BadRequestException(
                    "Path restaurantId " + restaurantId +
                            " does not match body restaurantId " + req.getRestaurantId()
            );
        }

        MenuItem saved = repo.save(toEntity(req));
        log.debug("Saved menu item with itemId={}", saved.getItemId());
        return toDTO(saved);
    }


    @Override
    @Transactional(readOnly = true)
    public Page<MenuResponseDTO> getMenuByRestaurant(Long restaurantId, Pageable pageable) {
        log.info("Fetching menu for restaurantId={}", restaurantId);
        // Return empty page rather than 404 — owner may have just set up their restaurant
        return repo.findByRestaurantIdAndDeletedFalse(restaurantId, pageable).map(this::toDTO);
    }

    @Override
    public MenuResponseDTO updateMenuItem(Long restaurantId, Long itemId, MenuRequestDTO req) {
        log.info("Updating itemId={} for restaurantId={}", itemId, restaurantId);

        MenuItem item = findActiveItemById(itemId);
        validateOwnership(item, restaurantId);

        item.setName(req.getName());
        item.setDescription(req.getDescription());
        item.setPrice(req.getPrice());
        item.setVeg(req.isVeg());
        item.setCuisineType(req.getCuisineType());
        item.setAvailable(req.isAvailable());
        item.setPincode(req.getPincode());
        if (req.getImageUrl() != null) {
            item.setImageUrl(req.getImageUrl());
        }

        return toDTO(repo.save(item));
    }


    @Override
    public void deleteMenuItem(Long restaurantId, Long itemId) {
        log.info("Soft-deleting itemId={} for restaurantId={}", itemId, restaurantId);

        MenuItem item = findActiveItemById(itemId);
        validateOwnership(item, restaurantId);

        item.setDeleted(true);
        repo.save(item);
        log.debug("Item {} marked as deleted", itemId);
    }


    @Override
    @Transactional(readOnly = true)
    public MenuResponseDTO getMenuItemById(Long itemId) {
        log.info("Fetching itemId={}", itemId);
        return toDTO(findActiveItemById(itemId));
    }


    @Override
    @Transactional(readOnly = true)
    public List<MenuResponseDTO> getMenuByPincode(String pincode) {
        log.info("Fetching menu for pincode={}", pincode);

        List<MenuItem> items = repo.findByPincodeAndDeletedFalse(pincode);
        if (items.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No menu items found for pincode: " + pincode
            );
        }
        return toDTOList(items);
    }

    // ── Search by name ──────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<MenuResponseDTO> searchByName(String name) {
        log.info("Searching menu items by name='{}'", name);
        List<MenuItem> items = repo.findByNameContainingIgnoreCaseAndDeletedFalse(name);
        if (items.isEmpty()) {
            throw new ResourceNotFoundException("No items found matching: " + name);
        }
        return toDTOList(items);
    }

    // ── Dynamic filter ──────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<MenuResponseDTO> filterMenu(
            Double minPrice, Double maxPrice,
            Boolean isVeg, String cuisineType,
            Boolean available, String pincode) {

        log.info("Filtering menu: minPrice={}, maxPrice={}, isVeg={}, cuisine={}, available={}, pincode={}",
                minPrice, maxPrice, isVeg, cuisineType, available, pincode);

        List<MenuItem> items = repo.findAll(
                MenuItemSpecification.filter(minPrice, maxPrice, isVeg, cuisineType, available, pincode)
        );

        if (items.isEmpty()) {
            throw new ResourceNotFoundException("No items match the given filters");
        }
        return toDTOList(items);
    }

    // ── Toggle availability ─────────────────────────────────
    @Override
    public MenuResponseDTO updateAvailability(Long itemId, boolean status) {
        log.info("Setting availability={} for itemId={}", status, itemId);

        MenuItem item = findActiveItemById(itemId);
        item.setAvailable(status);
        return toDTO(repo.save(item));
    }

    // ── All available items ─────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<MenuResponseDTO> getAllAvailable() {
        log.info("Fetching all available menu items");
        return toDTOList(repo.findByAvailableTrueAndDeletedFalse());
    }

    // ── Popular items (top 10) ──────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<MenuResponseDTO> getPopularItems() {
        log.info("Fetching popular menu items");
        return toDTOList(repo.findPopularItems(PageRequest.of(0, 10)));
    }

    // ── Paginated full list ─────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public Page<MenuResponseDTO> getAllMenuPaged(Pageable pageable) {
        log.info("Fetching all menu items paged: page={}, size={}",
                pageable.getPageNumber(), pageable.getPageSize());

        return repo.findAll(MenuItemSpecification.filter(
                        null, null, null, null, null, null), pageable)
                .map(this::toDTO);
    }

    // ── Private helpers ─────────────────────────────────────

    private MenuItem findActiveItemById(Long itemId) {
        return repo.findByItemIdAndDeletedFalse(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Menu item not found with ID: " + itemId
                ));
    }

    private void validateOwnership(MenuItem item, Long restaurantId) {
        if (!item.getRestaurantId().equals(restaurantId)) {
            throw new BadRequestException(
                    "Item " + item.getItemId() + " does not belong to restaurant " + restaurantId
            );
        }
    }

    // ── Manual DTO ↔ Entity mapping ─────────────────────────

    private MenuItem toEntity(MenuRequestDTO dto) {
        return MenuItem.builder()
                .name(dto.getName())
                .description(dto.getDescription())
                .price(dto.getPrice())
                .restaurantId(dto.getRestaurantId())
                .pincode(dto.getPincode())
                .isVeg(dto.isVeg())
                .cuisineType(dto.getCuisineType())
                .available(dto.isAvailable())
                .imageUrl(dto.getImageUrl())
                .deleted(false)
                .build();
    }

    private MenuResponseDTO toDTO(MenuItem entity) {
        return MenuResponseDTO.builder()
                .itemId(entity.getItemId())
                .name(entity.getName())
                .description(entity.getDescription())
                .price(entity.getPrice())
                .restaurantId(entity.getRestaurantId())
                .pincode(entity.getPincode())
                .isVeg(entity.isVeg())
                .cuisineType(entity.getCuisineType())
                .available(entity.isAvailable())
                .imageUrl(entity.getImageUrl())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }



    private List<MenuResponseDTO> toDTOList(List<MenuItem> items) {
        return items.stream().map(this::toDTO).collect(Collectors.toList());
    }
}