import { Component, inject, signal, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { FoodCoverComponent } from '../../shared/components/food-cover/food-cover.component';
import { CartService } from '../../core/services/cart.service';
import { OrderService } from '../../core/services/order.service';

const COUPON_KEY        = 'hungerhault_coupon';
const PENDING_ORDER_KEY = 'hh_pending_order';

@Component({
  selector: 'app-cart',
  standalone: true,
  imports: [RouterLink, CommonModule, FormsModule, NavbarComponent, FoodCoverComponent],
  templateUrl: './cart.component.html',
  styleUrl: './cart.component.css'
})
export class CartComponent implements OnInit {
  cart         = inject(CartService);
  orderService = inject(OrderService);

  // Coupon state — restored from localStorage on init
  private savedCoupon = this.loadSavedCoupon();
  couponInput     = this.savedCoupon?.code ?? '';
  couponApplied   = signal(this.savedCoupon?.code ?? '');
  couponError     = signal('');
  discountAmount  = signal(this.savedCoupon?.discount ?? 0);

  /** Proxied from OrderService — shared with checkout, no localStorage needed */
  get isFirstOrder() { return this.orderService.isFirstOrder; }

  // Available coupons — must match backend application.yml app.discount.coupons
  // IMPORTANT: any code added here must also exist in the backend coupon map
  private readonly COUPONS: Record<string, { type: 'pct'; value: number; min: number; desc: string }> = {
    SAVE20:    { type: 'pct', value: 20, min: 500, desc: '20% off on orders ₹500+' },
    FESTIVE50: { type: 'pct', value: 50, min: 0,   desc: '50% off — Festive Special!' },
  };

  ngOnInit() {
    // User is actively on the cart — any previous pending order is abandoned
    sessionStorage.removeItem(PENDING_ORDER_KEY);

    // Re-validate the coupon loaded from localStorage against the current coupon map.
    // Removes stale codes (e.g. FLAT50) that no longer exist.
    const savedCode = this.couponApplied();
    if (savedCode && !this.COUPONS[savedCode]) {
      this.couponApplied.set('');
      this.couponInput = '';
      this.discountAmount.set(0);
      localStorage.removeItem(COUPON_KEY);
    }

    // Check first-order status from backend — result stored in OrderService signal
    this.orderService.checkFirstOrderStatus();
  }

  applyCoupon() {
    const code = this.couponInput.toUpperCase().trim();
    const coupon = this.COUPONS[code];
    const subtotal = this.cart.totalPrice();

    if (!coupon) {
      this.couponError.set('Invalid coupon code. Try SAVE20 or FESTIVE50.');
      this.discountAmount.set(0);
      this.couponApplied.set('');
      localStorage.removeItem(COUPON_KEY);
      return;
    }

    if (subtotal < coupon.min) {
      this.couponError.set(`Minimum order ₹${coupon.min} required for ${code}.`);
      this.discountAmount.set(0);
      this.couponApplied.set('');
      localStorage.removeItem(COUPON_KEY);
      return;
    }

    const disc = Math.round(subtotal * coupon.value / 100);

    this.discountAmount.set(disc);
    this.couponApplied.set(code);
    this.couponError.set('');
    localStorage.setItem(COUPON_KEY, JSON.stringify({ code, discount: disc }));
  }

  removeCoupon() {
    this.couponInput = '';
    this.couponApplied.set('');
    this.couponError.set('');
    this.discountAmount.set(0);
    localStorage.removeItem(COUPON_KEY);
  }

  get subtotal()      { return this.cart.totalPrice(); }
  get deliveryFee()   { return this.subtotal >= 500 ? 0 : 30; }
  get taxableAmount() { return this.subtotal - this.discountAmount(); }
  // Tax is applied on the amount after discount — matches backend CartService.calculateCart()
  get taxAmount()     { return Math.round(this.taxableAmount * 0.05); }
  get finalTotal()    { return this.taxableAmount + this.deliveryFee + this.taxAmount; }

  private loadSavedCoupon(): { code: string; discount: number } | null {
    try {
      // Support both old and new key names
      const raw = localStorage.getItem(COUPON_KEY) || localStorage.getItem('foodexpress_coupon');
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }
}
