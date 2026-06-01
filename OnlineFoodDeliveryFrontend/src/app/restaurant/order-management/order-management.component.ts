import { Component, inject, signal, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { AppDatePipe } from '../../shared/pipes/app-date.pipe';
import { OrderService } from '../../core/services/order.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { OrderResponse, OrderItemResponse } from '../../core/models/order.model';
import { catchError, forkJoin, interval, Observable, of, Subscription, switchMap } from 'rxjs';

@Component({
  selector: 'app-order-management',
  standalone: true,
  imports: [CommonModule, NavbarComponent, AppDatePipe],
  templateUrl: './order-management.component.html',
  styleUrl: './order-management.component.css'
})
export class OrderManagementComponent implements OnInit, OnDestroy {
  private orderService      = inject(OrderService);
  private restaurantService = inject(RestaurantService);

  orders            = signal<OrderResponse[]>([]);
  orderItems        = signal<Record<number, OrderItemResponse[]>>({});
  loading           = signal(true);
  restaurantPending = signal(false);
  activeFilter      = signal('ALL');
  error             = signal('');
  success           = signal('');
  private pollSub?: Subscription;
  private knownPendingIds = new Set<number>();

  /**
   * Returns items for an order.
   * undefined  = fetch not yet completed (show spinner)
   * []         = fetch done but returned nothing (show nothing — don't spin forever)
   * [...]      = items loaded successfully
   */
  getItems(orderId: number): OrderItemResponse[] | undefined {
    return this.orderItems()[orderId];
  }

  /** Total item count label e.g. "2 items" */
  itemCountLabel(orderId: number): string {
    const items = this.getItems(orderId);
    if (!items || !items.length) return '';
    const total = items.reduce((s, i) => s + i.quantity, 0);
    return `${total} item${total !== 1 ? 's' : ''}`;
  }

  readonly tabFilters = [
    { key: 'ALL',       label: 'All' },
    { key: 'NEW',       label: '🆕 New' },
    { key: 'ACCEPTED',  label: '✓ Accepted' },
    { key: 'PREPARING', label: '👨‍🍳 Preparing' },
    { key: 'DELIVERED', label: '✅ Delivered' },
    { key: 'CANCELLED', label: '✕ Cancelled' },
  ];

  get filteredOrders(): OrderResponse[] {
    const f = this.activeFilter();
    if (f === 'ALL') return this.orders();
    if (f === 'NEW') return this.orders().filter(o => o.status === 'PENDING');
    return this.orders().filter(o => o.status === f);
  }

  tabCount(key: string): number {
    if (key === 'ALL') return this.orders().length;
    if (key === 'NEW') return this.orders().filter(o => o.status === 'PENDING').length;
    return this.orders().filter(o => o.status === key).length;
  }

  private resolvedRestaurantId = 0;

  private get cacheKey(): string {
    return `restaurantId_${localStorage.getItem('customerId') || 'unknown'}`;
  }

  get restaurantId(): number {
    return this.resolvedRestaurantId;
  }

  ngOnInit() {
    const ownerId = (localStorage.getItem('customerId') || '').trim();
    let notFound = false;
    this.restaurantService.getMyRestaurant(ownerId)
      .pipe(catchError(err => {
        if (err.status === 404) notFound = true;
        return of(null);
      }))
      .subscribe(r => {
        if (r) {
          if (!r.approved) {
            this.restaurantPending.set(true);
            this.loading.set(false);
            return;
          }
          this.resolvedRestaurantId = r.restaurantId;
          localStorage.setItem(this.cacheKey, String(r.restaurantId));
          localStorage.setItem('restaurantId', String(r.restaurantId));
        } else if (!notFound) {
          // Network/server error — use per-owner cache so existing approved owners aren't locked out
          this.resolvedRestaurantId = Number(localStorage.getItem(this.cacheKey) || '0');
        }

        if (this.restaurantId > 0) {
          this.requestNotificationPermission();
          this.loadOrders();
          this.pollSub = interval(15000).pipe(
            switchMap(() => this.orderService.getOrdersByRestaurant(this.restaurantId)
              .pipe(catchError(() => of(null))))
          ).subscribe(orders => {
            if (orders) {
              this.checkForNewOrders(orders);
              this.orders.set(orders);
              const known = this.orderItems();
              const missing = orders.filter(o => !known[o.orderId]);
              if (missing.length > 0) this.fetchItemsForOrders(missing);
            }
          });
        } else {
          this.error.set('No restaurant found. Please go to the Dashboard to register your restaurant first.');
          this.loading.set(false);
        }
      });
  }

  loadOrders() {
    this.orderService.getOrdersByRestaurant(this.restaurantId)
      .pipe(catchError(() => { this.error.set('Could not load orders.'); return of([]); }))
      .subscribe(orders => {
        // Seed known IDs on first load — don't notify for existing orders
        orders.filter(o => o.status === 'PENDING').forEach(o => this.knownPendingIds.add(o.orderId));
        this.orders.set(orders);
        this.loading.set(false);
        this.fetchItemsForOrders(orders);
      });
  }

  /** Fetch line-items for all orders in parallel, merge into orderItems map */
  private fetchItemsForOrders(orders: OrderResponse[]) {
    if (orders.length === 0) return;
    const fetches: Record<string, Observable<OrderItemResponse[]>> = {};
    orders.forEach(o => {
      fetches[o.orderId] = this.orderService.getOrderItems(o.orderId)
        .pipe(catchError(() => of([] as OrderItemResponse[])));
    });
    forkJoin(fetches).subscribe(results => {
      const map: Record<number, OrderItemResponse[]> = {};
      Object.entries(results).forEach(([id, items]) => { map[Number(id)] = items; });
      this.orderItems.update(existing => ({ ...existing, ...map }));
    });
  }

  /** Request browser notification permission once */
  private requestNotificationPermission() {
    if ('Notification' in window && Notification.permission === 'default') {
      Notification.requestPermission();
    }
  }

  /** Detect truly new PENDING orders (not seen before) and fire a notification */
  private checkForNewOrders(incoming: OrderResponse[]) {
    const newPending = incoming.filter(
      o => o.status === 'PENDING' && !this.knownPendingIds.has(o.orderId)
    );

    newPending.forEach(order => {
      this.knownPendingIds.add(order.orderId);
      this.fireNotification(order);
    });

    if (newPending.length > 0) {
      this.showSuccess(`🆕 ${newPending.length} new order${newPending.length > 1 ? 's' : ''} received!`);
    }
  }

  private fireNotification(order: OrderResponse) {
    if ('Notification' in window && Notification.permission === 'granted') {
      new Notification('🆕 New Order on HungerHalt!', {
        body: `Order #${order.orderId} from ${order.customerName || 'a customer'} — ₹${order.totalAmount?.toFixed(2)}`,
        icon: '/favicon.ico',
        tag: `order-${order.orderId}`,  // prevents duplicate notifications
      });
    }
  }

  updateStatus(order: OrderResponse, status: string) {
    this.orderService.updateOrderStatus(order.orderId, status)
      .pipe(catchError(err => {
        this.error.set(err.error?.message || 'Status update failed.');
        return of(null);
      }))
      .subscribe(updated => {
        if (updated) {
          this.orders.update(list => list.map(o =>
            o.orderId === updated.orderId ? { ...updated, customerName: o.customerName } : o
          ));
          this.showSuccess(`Order #${updated.orderId} → ${updated.status}`);
        }
      });
  }

  private showSuccess(msg: string) {
    this.error.set('');
    this.success.set(msg);
    setTimeout(() => this.success.set(''), 4000);
  }

  nextStatus(current: string): string | null {
    const flow: Record<string, string> = {
      PENDING:  'ACCEPTED',
      ACCEPTED: 'PREPARING',
      // PREPARING is the final restaurant action — delivery agent picks up from here
    };
    return flow[current] ?? null;
  }

  nextStatusLabel(current: string): string {
    const labels: Record<string, string> = {
      PENDING:  '✓ Accept Order',
      ACCEPTED: '👨‍🍳 Mark Preparing',
    };
    return labels[current] ?? '';
  }

  nextStatusClass(current: string): string {
    const classes: Record<string, string> = {
      PENDING:  'btn-primary',
      ACCEPTED: 'btn-accent',
    };
    return classes[current] ?? 'btn-primary';
  }

  isNewOrder(status: string): boolean { return status === 'PENDING'; }
  isTerminal(status: string): boolean {
    return status === 'DELIVERED' || status === 'CANCELLED' || status === 'PREPARING';
  }

  statusClass(status: string): string {
    const map: Record<string, string> = {
      PENDING: 'warning', ACCEPTED: 'primary',
      PREPARING: 'accent',
      DELIVERED: 'success', CANCELLED: 'error'
    };
    return map[status] || 'secondary';
  }

  ngOnDestroy() { this.pollSub?.unsubscribe(); }
}
