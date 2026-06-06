package com.cts.OrderManagementService.client;

import com.cts.OrderManagementService.dto.MenuItemResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "MENU-SERVICE", path = "/menu")
public interface MenuClient {

    @GetMapping("/{itemId}")
    MenuItemResponse getMenuItemById(@PathVariable Long itemId);
}