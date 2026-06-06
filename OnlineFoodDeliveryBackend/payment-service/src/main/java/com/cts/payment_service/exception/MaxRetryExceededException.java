package com.cts.payment_service.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class MaxRetryExceededException extends RuntimeException{
    public  MaxRetryExceededException(String message) {
        super(message);
    }
}
