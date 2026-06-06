package com.cts.payment_service.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_GATEWAY)
public class PaymentGatewayException extends RuntimeException{
    public PaymentGatewayException(String message){
        super(message);
    }
}
