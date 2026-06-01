import { Component, inject, signal, OnInit, OnDestroy } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { AppDatePipe } from '../../shared/pipes/app-date.pipe';
import { StarRatingComponent } from '../../shared/components/star-rating/star-rating.component';
import { OrderService } from '../../core/services/order.service';
import { NotificationService } from '../../core/services/notification.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { OrderResponse } from '../../core/models/order.model';
import { catchError, of, interval, Subscription, switchMap } from 'rxjs';

@Component({
  selector: 'app-order-history',
  standalone: true,
  imports: [RouterLink, CommonModule, FormsModule, NavbarComponent, StarRatingComponent, AppDatePipe],
  templateUrl: './order-history.component.html',
  styleUrl: './order-history.component.css'
})
export class OrderHistoryComponent implements OnInit, OnDestroy {
  private orderService = inject(OrderService);
  private ns           = inject(NotificationService);
  restaurantService    = inject(RestaurantService);

  orders         = signal<OrderResponse[]>([]);
  loading        = signal(true);
  cancellingIds  = signal<Set<number>>(new Set());

  // Track last known statuses to detect changes for notifications
  private lastStatusMap: Record<number, string> = {};
  private pollSub?: Subscription;

  // Per-order pending rating (before submit)
  pendingRatings:   Record<number, number>  = {};
  pendingReviews:   Record<number, string>  = {};
  submittedRatings: Record<number, boolean> = {};

  /** Load any saved text review from localStorage */
  getSavedReview(orderId: number): string {
    try { return JSON.parse(localStorage.getItem(`hh_review_${orderId}`) || 'null')?.text || ''; }
    catch { return ''; }
  }

  ngOnInit() {
    this.restaurantService.loadNames();
    this.loadOrders();

    // Poll every 15s to detect status changes and fire notifications
    this.pollSub = interval(15000).pipe(
      switchMap(() => this.orderService.getMyOrders().pipe(catchError(() => of(null))))
    ).subscribe(orders => {
      if (!orders) return;
      orders.forEach(order => {
        const prev = this.lastStatusMap[order.orderId];
        if (prev && prev !== order.status) {
          this.notifyStatusChange(order.orderId, prev, order.status);
        }
        this.lastStatusMap[order.orderId] = order.status;
      });
      this.orders.set(orders);
    });
  }

  private loadOrders() {
    this.orderService.getMyOrders().subscribe({
      next: (o) => {
        this.orders.set(o);
        // Build initial status map (no notifications on first load)
        o.forEach(order => { this.lastStatusMap[order.orderId] = order.status; });
        this.loading.set(false);
      },
      error: () => this.loading.set(false)
    });
  }

  private notifyStatusChange(orderId: number, from: string, to: string) {
    const msgs: Record<string, string> = {
      ACCEPTED:  `✓ Order #${orderId} accepted by restaurant!`,
      PREPARING: `👨‍🍳 Order #${orderId} is being prepared!`,
      DELIVERED: `🎉 Order #${orderId} delivered! Please rate your experience.`,
      CANCELLED: `❌ Order #${orderId} was cancelled.`,
    };
    const msg = msgs[to] || `Order #${orderId} status: ${to}`;
    const type = to === 'DELIVERED' ? 'success' : to === 'CANCELLED' ? 'error' : 'info';
    this.ns.show(msg, type, 7000);
  }

  submitRating(order: OrderResponse) {
    const rating = this.pendingRatings[order.orderId];
    if (!rating) return;
    this.orderService.rateOrder(order.orderId, rating)
      .pipe(catchError(() => of(null)))
      .subscribe(updated => {
        if (updated) {
          // Save text review to localStorage
          const reviewText = (this.pendingReviews[order.orderId] || '').trim();
          localStorage.setItem(`hh_review_${order.orderId}`, JSON.stringify({
            orderId: order.orderId,
            restaurantId: order.restaurantId,
            rating,
            text: reviewText,
            date: new Date().toISOString()
          }));
          this.submittedRatings[order.orderId] = true;
          this.orders.update(list =>
            list.map(o => o.orderId === order.orderId ? { ...o, rating } : o)
          );
          this.ns.success(`Thanks for your review! ⭐`);
        }
      });
  }

  canCancel(status: string): boolean {
    return status === 'PENDING' || status === 'ACCEPTED';
  }

  cancelOrder(order: OrderResponse) {
    if (!confirm(`Cancel Order #${order.orderId}? This cannot be undone.`)) return;
    this.cancellingIds.update(s => new Set(s).add(order.orderId));
    this.orderService.cancelOrder(order.orderId)
      .pipe(catchError(() => of(null)))
      .subscribe(updated => {
        this.cancellingIds.update(s => { const n = new Set(s); n.delete(order.orderId); return n; });
        if (updated) {
          this.orders.update(list =>
            list.map(o => o.orderId === order.orderId ? { ...o, status: 'CANCELLED' } : o)
          );
          this.ns.show(`Order #${order.orderId} has been cancelled.`, 'error', 5000);
        } else {
          this.ns.show('Could not cancel the order. Please try again.', 'error', 4000);
        }
      });
  }

  /** If the order has a rating it was definitely delivered — use that as ground truth */
  effectiveOrderStatus(order: OrderResponse): string {
    if (order.rating || this.submittedRatings[order.orderId]) return 'DELIVERED';
    return order.status;
  }

  statusClass(status: string) {
    const map: Record<string, string> = {
      DELIVERED: 'success', CANCELLED: 'error',
      PENDING: 'warning',   ACCEPTED: 'primary',
      PREPARING: 'accent',
    };
    return map[status] || 'secondary';
  }

  ngOnDestroy() { this.pollSub?.unsubscribe(); }
}
