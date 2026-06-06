package com.cts.OrderManagementService.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class CartAlreadyOrderedException extends RuntimeException {
    public CartAlreadyOrderedException(String message) {
        super(message);
    }
}