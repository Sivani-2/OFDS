package com.delivery.deliveryservice.controller;

import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.delivery.CreateDeliveryRequest;
import com.delivery.deliveryservice.dto.delivery.DeliveryResponse;
import com.delivery.deliveryservice.dto.delivery.LocationDto;
import com.delivery.deliveryservice.dto.delivery.UpdateStatusRequest;
import com.delivery.deliveryservice.service.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/delivery")
@RequiredArgsConstructor
@Slf4j
@Validated
@Tag(
        name = "Delivery",
        description = "Manages delivery lifecycle — creation, status updates, " +
                "OTP-verified completion, and real-time tracking"
)
public class DeliveryController {

    private final DeliveryService deliveryService;

    @Operation(
            summary     = "Create a new delivery",
            description = "Creates a delivery record for a confirmed order. " +
                    "Validates that the order exists via Order Service and " +
                    "the assigned agent has DELIVERY_AGENT role via Customer Service. " +
                    "Auto-generates a 6-digit OTP and sends SMS notification to customer. " +
                    "Only callable by ADMIN or RESTAURANT_OWNER role. " +
                    "Prevents duplicate deliveries for the same orderId."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description  = "Delivery created successfully",
                    content      = @Content(schema = @Schema(implementation = DeliveryResponse.class))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description  = "Invalid request — missing orderId, agentId, or ETA"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409",
                    description  = "Delivery already exists for this orderId"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403",
                    description  = "Insufficient role — requires ADMIN or RESTAURANT_OWNER"
            )
    })
    @PostMapping
    public ResponseEntity<ApiResponse<DeliveryResponse>> createDelivery(
            @Valid @RequestBody CreateDeliveryRequest request) {
        log.info("POST /api/delivery - orderId={}", request.getOrderId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(deliveryService.createDelivery(request));
    }

    @Operation(
            summary     = "Update delivery status",
            description = "Updates the delivery status following the flow: " +
                    "ASSIGNED → PICKED_UP → OUT_FOR_DELIVERY → DELIVERED. " +
                    "The DELIVERED transition requires a valid OTP in the request body " +
                    "— OTP must match, must not be expired (30 min), and must not have been used before. " +
                    "A notification is sent to the customer on every status change."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "Delivery status updated successfully",
                    content      = @Content(schema = @Schema(implementation = DeliveryResponse.class))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description  = "OTP missing or invalid when status is DELIVERED"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description  = "Delivery not found for given orderId"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            )
    })
    @PutMapping("/{orderId}/status")
    public ResponseEntity<ApiResponse<DeliveryResponse>> updateStatus(
            @Parameter(
                    description = "The order ID whose delivery status needs to be updated",
                    required    = true,
                    example     = "3"
            )
            @PathVariable Long orderId,
            @Valid @RequestBody UpdateStatusRequest request) {
        log.info("PUT /api/delivery/{}/status - status={}", orderId, request.getStatus());
        return ResponseEntity.ok(deliveryService.updateStatus(orderId, request));
    }

    @Operation(
            summary     = "Track delivery by order ID",
            description = "Returns the current delivery status, assigned agent ID, " +
                    "and estimated time of arrival for a given order. " +
                    "Accessible by any authenticated user — customer can track their own order."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "Delivery details fetched successfully",
                    content      = @Content(schema = @Schema(implementation = DeliveryResponse.class))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description  = "No delivery found for the given orderId"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            )
    })
    @GetMapping("/track/{orderId}")
    public ResponseEntity<ApiResponse<DeliveryResponse>> trackDelivery(
            @Parameter(
                    description = "The order ID to track delivery for",
                    required    = true,
                    example     = "3"
            )
            @PathVariable Long orderId) {
        log.info("GET /api/delivery/track/{}", orderId);
        return ResponseEntity.ok(deliveryService.trackByOrderId(orderId));
    }

    @Operation(
            summary     = "Agent pushes live GPS coordinates",
            description = "Stores the agent's current latitude/longitude in memory. " +
                    "Called by the delivery agent app every few seconds while on a delivery. " +
                    "Location is stored in-memory only (not persisted to DB) so it is always current."
    )
    @PutMapping("/{orderId}/location")
    public ResponseEntity<Void> updateAgentLocation(
            @PathVariable Long orderId,
            @RequestBody LocationDto dto) {
        log.info("PUT /api/delivery/{}/location - lat={}, lng={}", orderId, dto.getLat(), dto.getLng());
        deliveryService.updateAgentLocation(orderId, dto.getLat(), dto.getLng());
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary     = "Get agent's current GPS location",
            description = "Returns the most recently received GPS coordinates for the delivery agent " +
                    "handling this order. Returns 204 No Content if the agent hasn't shared location yet."
    )
    @GetMapping("/{orderId}/location")
    public ResponseEntity<LocationDto> getAgentLocation(
            @PathVariable Long orderId) {
        log.info("GET /api/delivery/{}/location", orderId);
        LocationDto loc = deliveryService.getAgentLocation(orderId);
        if (loc == null) {
            return ResponseEntity.noContent().build();   // 204 — agent not sharing yet
        }
        return ResponseEntity.ok(loc);
    }

    @Operation(
            summary     = "Get all deliveries assigned to an agent",
            description = "Returns all delivery records assigned to the given delivery agent ID. " +
                    "Used by the delivery agent dashboard to list their active and past deliveries."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "Deliveries fetched successfully"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            )
    })
    @GetMapping("/agent/{agentId}")
    public ResponseEntity<ApiResponse<java.util.List<DeliveryResponse>>> getDeliveriesByAgent(
            @Parameter(
                    description = "The customer ID of the delivery agent",
                    required    = true
            )
            @PathVariable String agentId) {
        log.info("GET /api/delivery/agent/{}", agentId);
        return ResponseEntity.ok(deliveryService.getDeliveriesByAgent(agentId));
    }
}