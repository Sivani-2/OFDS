/** Matches the backend OrderItemResponse DTO */
export interface OrderItemResponse {
  orderItemId?: number;
  itemId: number;
  itemName: string;
  quantity: number;
  unitPrice: number;
  totalPrice?: number;
}

export interface CartItemRequest {
  itemId: number;
  quantity: number;
}

/** Matches the backend Cart entity returned by POST /api/cart/add */
export interface BackendCart {
  cartId: number;
  customerId: string;
  restaurantId: number;
  isActive: boolean;
  couponCode?: string;
  items: BackendCartItem[];
  createdAt: string;
}

export interface BackendCartItem {
  cartItemId: number;
  itemId: number;
  quantity: number;
}

/** Matches the backend Order entity returned by POST /api/orders/place */
export interface OrderResponse {
  orderId: number;
  customerId: string;
  customerName?: string;
  restaurantId: number;
  subtotal: number;
  discountAmount: number;
  sgst: number;
  cgst: number;
  deliveryCharge: number;
  totalAmount: number;
  couponCode?: string;
  status: string;
  rating?: number;
  deliveryAddress?: string;
  pincode?: string;
  createdAt: string;
  updatedAt?: string;
  items?: OrderItemResponse[];   // populated lazily after a separate /items fetch
}

export interface OrderRequest {
  restaurantId: number;
  items: { itemId: number; quantity: number }[];
  deliveryAddress: string;
  pincode: string;
}

/** Client-side cart item — holds the full MenuResponseDTO for display */
export interface CartItem {
  item: import('./menu.model').MenuResponseDTO;
  quantity: number;
}
