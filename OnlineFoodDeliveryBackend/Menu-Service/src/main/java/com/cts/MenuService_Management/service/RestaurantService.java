package com.cts.MenuService_Management.service;

import com.cts.MenuService_Management.dto.RestaurantRequest;
import com.cts.MenuService_Management.dto.RestaurantResponse;

import java.util.List;

public interface RestaurantService {
    List<RestaurantResponse> getAllApproved();
    RestaurantResponse getById(Long id);
    List<RestaurantResponse> getByPincode(String pincode);
    RestaurantResponse getMyRestaurant(String ownerId);
    List<RestaurantResponse> getPending();
    RestaurantResponse create(RestaurantRequest request);
    RestaurantResponse update(Long id, RestaurantRequest request);
    RestaurantResponse approve(Long id);
    void rate(Long id, int rating);
}
