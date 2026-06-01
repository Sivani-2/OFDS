export type DeliveryStatus = 'ASSIGNED' | 'PICKED_UP' | 'OUT_FOR_DELIVERY' | 'DELIVERED';

/** POST /api/delivery */
export interface CreateDeliveryRequest {
  orderId: number;
  agentId: string;
  estimatedTimeOfArrival?: string | null; // ISO datetime e.g. "2025-05-14T18:30:00"
  // Optional order context stored on the delivery row for quick access by agents
  restaurantId?: number;
  customerName?: string;
  deliveryAddress?: string;
  pincode?: string;
  orderCreatedAt?: string;
}

/** PUT /api/delivery/{orderId}/status */
export interface UpdateDeliveryStatusRequest {
  status: DeliveryStatus;
  otp?: string; // required only when status = DELIVERED
}

export interface DeliveryResponse {
  deliveryId: number;
  orderId: number;
  restaurantId?: number;               // populated from order at delivery creation time
  agentId: string;
  status: DeliveryStatus;
  otp?: string;                        // customer sees this on tracking page
  estimatedTimeOfArrival: string | null;
  orderCreatedAt?: string;             // order placement time — for ETA display
  customerName?: string;               // copied from order at delivery creation time
  deliveryAddress?: string;            // copied from order at delivery creation time
  pincode?: string;
  createdAt: string;
  updatedAt: string;
}

/** Backend wraps every response in ApiResponse<T> */
export interface DeliveryApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  error?: string;
  timestamp: string;
}

// Keep OTP types used by delivery/otp pages
export interface OtpVerifyRequest {
  orderId: number;
  otpCode: string;
}
