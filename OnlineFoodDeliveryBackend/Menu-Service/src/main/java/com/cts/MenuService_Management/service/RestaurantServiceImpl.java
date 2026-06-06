package com.cts.MenuService_Management.service;

import com.cts.MenuService_Management.dto.RestaurantRequest;
import com.cts.MenuService_Management.dto.RestaurantResponse;
import com.cts.MenuService_Management.entity.Restaurant;
import com.cts.MenuService_Management.exception.ResourceNotFoundException;
import com.cts.MenuService_Management.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RestaurantServiceImpl implements RestaurantService {

    private final RestaurantRepository restaurantRepository;

    @Override
    public List<RestaurantResponse> getAllApproved() {
        return restaurantRepository.findByApprovedTrueAndActiveTrue()
                .stream().map(this::mapToResponse).toList();
    }

    @Override
    public RestaurantResponse getById(Long id) {
        return mapToResponse(findById(id));
    }

    @Override
    public List<RestaurantResponse> getByPincode(String pincode) {
        return restaurantRepository.findByPincodeAndApprovedTrueAndActiveTrue(pincode)
                .stream().map(this::mapToResponse).toList();
    }

    @Override
    public RestaurantResponse getMyRestaurant(String ownerId) {
        return mapToResponse(restaurantRepository.findByOwnerIdAndActiveTrue(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No restaurant found for owner: " + ownerId)));
    }

    @Override
    public List<RestaurantResponse> getPending() {
        return restaurantRepository.findByApprovedFalse()
                .stream().map(this::mapToResponse).toList();
    }

    @Override
    public RestaurantResponse create(RestaurantRequest request) {
        Restaurant restaurant = Restaurant.builder()
                .name(request.getName())
                .description(request.getDescription())
                .address(request.getAddress())
                .pincode(request.getPincode())
                .cuisineType(request.getCuisineType())
                .imageUrl(request.getImageUrl())
                .openingTime(request.getOpeningTime())
                .closingTime(request.getClosingTime())
                .ownerId(request.getOwnerId())
                .build();
        RestaurantResponse saved = mapToResponse(restaurantRepository.save(restaurant));
        log.info("New restaurant registered: id={}, name={}, ownerId={}",
                saved.getRestaurantId(), saved.getName(), saved.getOwnerId());
        return saved;
    }

    @Override
    public RestaurantResponse update(Long id, RestaurantRequest request) {
        Restaurant restaurant = findById(id);
        if (request.getName()        != null) restaurant.setName(request.getName());
        if (request.getDescription() != null) restaurant.setDescription(request.getDescription());
        if (request.getAddress()     != null) restaurant.setAddress(request.getAddress());
        if (request.getPincode()     != null) restaurant.setPincode(request.getPincode());
        if (request.getCuisineType() != null) restaurant.setCuisineType(request.getCuisineType());
        if (request.getImageUrl()    != null) restaurant.setImageUrl(request.getImageUrl());
        if (request.getOpeningTime() != null) restaurant.setOpeningTime(request.getOpeningTime());
        if (request.getClosingTime() != null) restaurant.setClosingTime(request.getClosingTime());
        return mapToResponse(restaurantRepository.save(restaurant));
    }

    @Override
    public RestaurantResponse approve(Long id) {
        Restaurant restaurant = findById(id);
        restaurant.setApproved(true);
        log.info("Restaurant approved by admin: id={}, name={}", id, restaurant.getName());
        return mapToResponse(restaurantRepository.save(restaurant));
    }

    @Override
    public void rate(Long id, int rating) {
        Restaurant restaurant = findById(id);
        restaurant.setRating(rating);
        restaurantRepository.save(restaurant);
    }

    private Restaurant findById(Long id) {
        return restaurantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + id));
    }

    private RestaurantResponse mapToResponse(Restaurant r) {
        return RestaurantResponse.builder()
                .restaurantId(r.getRestaurantId())
                .name(r.getName())
                .description(r.getDescription())
                .address(r.getAddress())
                .pincode(r.getPincode())
                .cuisineType(r.getCuisineType())
                .imageUrl(r.getImageUrl())
                .openingTime(r.getOpeningTime())
                .closingTime(r.getClosingTime())
                .ownerId(r.getOwnerId())
                .approved(r.isApproved())
                .active(r.isActive())
                .rating(r.getRating())
                .createdAt(r.getCreatedAt())
                .build();
    }
}
