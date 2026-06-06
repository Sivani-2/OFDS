package com.delivery.deliveryservice.controller;

import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.notification.NotificationRequest;
import com.delivery.deliveryservice.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notification")
@RequiredArgsConstructor
@Slf4j
@Tag(
        name = "Notification",
        description = "Handles SMS and EMAIL notification dispatch for delivery events. " +
                "Currently simulated via logs — " +
                "plug in Twilio (SMS) or SendGrid (EMAIL) to go live."
)
public class NotificationController {

    private final NotificationService notificationService;

    @Operation(
            summary     = "Send a notification",
            description = "Dispatches an SMS or EMAIL notification for a given order. " +
                    "Internally called by DeliveryService on every status change — " +
                    "SMS on ASSIGNED/PICKED_UP/OUT_FOR_DELIVERY, EMAIL on DELIVERED. " +
                    "Can also be called manually for testing. " +
                    "Notification type must be 'SMS' or 'EMAIL'. " +
                    "Currently logs the dispatch — no real SMS/email sent in test mode."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "Notification dispatched successfully",
                    content      = @Content(schema = @Schema(implementation = String.class))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description  = "Invalid request — missing orderId or message"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            )
    })
    @PostMapping("/send")
    public ResponseEntity<ApiResponse<String>> sendNotification(
            @Valid @RequestBody NotificationRequest request) {
        log.info("POST /api/notification/send - orderId={}", request.getOrderId());
        return ResponseEntity.ok(notificationService.sendNotification(request));
    }
}