import { Component, inject, signal, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { CartService } from '../../core/services/cart.service';
import { OrderService } from '../../core/services/order.service';
import { CustomerService } from '../../core/services/customer.service';
import { switchMap, of } from 'rxjs';

const PENDING_ORDER_KEY = 'hh_pending_order';
const COUPON_KEY        = 'hungerhault_coupon';

@Component({
  selector: 'app-checkout',
  standalone: true,
  imports: [ReactiveFormsModule, CommonModule, NavbarComponent],
  templateUrl: './checkout.component.html',
  styleUrl: './checkout.component.css'
})
export class CheckoutComponent implements OnInit {
  private fb = inject(FormBuilder);
  private cart = inject(CartService);
  private orderService = inject(OrderService);
  private customerService = inject(CustomerService);
  private router = inject(Router);

  loading = signal(false);
  error   = signal('');
  cart$   = this.cart;

  // Coupon — read from localStorage (set by cart page)
  couponCode     = '';
  discountAmount = 0;

  // First-order flag — read from OrderService signal (set by cart page via checkFirstOrderStatus())
  get isFirstOrder() { return this.orderService.isFirstOrder(); }

  form = this.fb.group({
    deliveryAddress: ['', Validators.required],
    pincode: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]]
  });

  // ── Price breakdown (mirrors cart component AND backend CartService.calculateCart) ──
  get subtotal()           { return this.cart.totalPrice(); }
  get deliveryFee()        { return this.subtotal >= 500 ? 0 : 30; }
  get taxableAmount()      { return this.subtotal - this.discountAmount; }
  // Tax on discounted subtotal — matches backend logic exactly
  get taxAmount()          { return Math.round(this.taxableAmount * 0.05); }
  /** Preview of the backend's 10% first-time-user discount — shown only when no coupon is applied */
  get firstOrderDiscount() { return Math.round(this.subtotal * 0.10); }
  get finalTotal()         { return this.taxableAmount + this.deliveryFee + this.taxAmount; }

  ngOnInit() {
    // If an order was just placed but payment not yet completed, go straight to payment
    const pendingOrderId = sessionStorage.getItem(PENDING_ORDER_KEY);
    if (pendingOrderId) {
      this.router.navigate(['/customer/payment', pendingOrderId]);
      return;
    }
    if (this.cart.cartItems().length === 0) { this.router.navigate(['/customer/cart']); return; }

    // Load coupon applied on cart page
    try {
      const raw = localStorage.getItem(COUPON_KEY) || localStorage.getItem('foodexpress_coupon');
      if (raw) {
        const saved = JSON.parse(raw);
        this.couponCode     = saved.code     || '';
        this.discountAmount = saved.discount || 0;
      }
    } catch { /* ignore */ }

    // Pre-fill delivery address from profile
    this.customerService.getMyProfile().subscribe({
      next: (p) => { this.form.patchValue({ deliveryAddress: p.address }); },
      error: () => {}
    });
  }

  placeOrder() {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.loading.set(true);
    this.error.set('');

    const customerId   = localStorage.getItem('customerId') || '';
    const restaurantId = this.cart.restaurantId()!;
    const cartItems    = this.cart.cartItems();
    const isFirstOrder = this.orderService.isFirstOrder();

    this.orderService.syncCartAndGetId(customerId, restaurantId, cartItems).pipe(
      // If a coupon is applied, send it to the backend cart before placing the order
      switchMap(backendCart => {
        if (this.couponCode) {
          return this.orderService.applyCouponToCart(backendCart.cartId, this.couponCode)
            .pipe(switchMap(() => of(backendCart)));
        }
        return of(backendCart);
      })
    ).subscribe({
      next: (backendCart) => {
        this.orderService.placeOrder(backendCart.cartId, this.couponCode ? false : isFirstOrder).subscribe({
          next: (order) => {
            // Cart is NOT cleared here — only after payment succeeds
            sessionStorage.setItem(PENDING_ORDER_KEY, String(order.orderId));
            this.orderService.markOrderPlaced(); // update in-memory signal — no localStorage
            this.router.navigate(['/customer/payment', order.orderId]);
          },
          error: (err) => {
            this.loading.set(false);
            this.error.set(err.error?.message || 'Failed to place order. Please try again.');
          }
        });
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(err.error?.message || 'Failed to prepare cart. Please try again.');
      }
    });
  }
}
