import { Component, inject, signal, OnInit, OnDestroy, ChangeDetectorRef } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CommonModule } from '@angular/common';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { AppDatePipe } from '../../shared/pipes/app-date.pipe';
import { OrderService } from '../../core/services/order.service';
import { DeliveryService } from '../../core/services/delivery.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { CustomerService } from '../../core/services/customer.service';
import { OrderResponse } from '../../core/models/order.model';
import { DeliveryResponse } from '../../core/models/delivery.model';
import { forkJoin, of } from 'rxjs';
import { catchError, map, switchMap, tap } from 'rxjs/operators';

const LOCATION_SESSION_KEY = 'hh_sharing_location_for';

export interface AgentOrderView {
  delivery: DeliveryResponse;
  order: OrderResponse | null;
}

@Component({
  selector: 'app-assigned-orders',
  standalone: true,
  imports: [RouterLink, CommonModule, NavbarComponent, AppDatePipe],
  templateUrl: './assigned-orders.component.html',
  styleUrl: './assigned-orders.component.css'
})
export class AssignedOrdersComponent implements OnInit, OnDestroy {
  private orderService    = inject(OrderService);
  private deliveryService = inject(DeliveryService);
  restaurantService       = inject(RestaurantService);
  private customerService = inject(CustomerService);
  private cdr             = inject(ChangeDetectorRef);

  /** Ticks every 30 s so ETA countdowns stay current in the template */
  private clockTick?: ReturnType<typeof setInterval>;

  /** null = checking, false = not approved, true = approved */
  approved         = signal<boolean | null>(null);

  activeTab        = signal<'available' | 'my-deliveries' | 'completed'>('available');
  agentOrders      = signal<AgentOrderView[]>([]);   // active (non-DELIVERED)
  completedOrders  = signal<AgentOrderView[]>([]);   // DELIVERED
  availableOrders  = signal<OrderResponse[]>([]);

  /** All orderIds ever handled by this agent — includes DELIVERED, used to suppress re-listing */
  private allHandledOrderIds = new Set<number>();

  loadingMine      = signal(true);
  loadingAvailable = signal(true);
  error            = signal('');
  acceptSuccess    = signal('');
  acceptingId      = signal<number | null>(null);

  // ETA selection per order (orderId → minutes)
  etaMap = signal<Record<number, number>>({});
  etaOptions = [20, 30, 45, 60, 90];

  setEta(orderId: number, minutes: number) {
    this.etaMap.update(m => ({ ...m, [orderId]: minutes }));
  }

  getEta(orderId: number): number {
    return this.etaMap()[orderId] ?? this.etaOptions[0];
  }

  /**
   * ETA display for the My Deliveries tab.
   *
   * Priority 1 — use the absolute ETA stored at delivery creation
   *   (= the moment the agent accepted + their chosen minutes).
   * Priority 2 — fall back to order creation time + 45 min.
   */
  formatOrderEta(view: AgentOrderView): string {
    const fmt = (due: Date): string => {
      const byTime = due.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: true });
      const diff   = Math.round((due.getTime() - Date.now()) / 60_000);
      if (diff > 0)  return `in ${diff} min (by ${byTime})`;
      if (diff === 0) return `arriving now (by ${byTime})`;
      return `⚡ Deliver ASAP — due by ${byTime}`;
    };

    // Priority 1: agent-set absolute ETA stored on the delivery record
    const agentEta = view.delivery.estimatedTimeOfArrival;
    if (agentEta) {
      const due = new Date(agentEta);
      if (!isNaN(due.getTime())) return fmt(due);
    }

    // Priority 2: order creation time + 45 min fallback
    const raw = view.delivery.orderCreatedAt
      || view.order?.createdAt
      || view.delivery.createdAt;
    if (!raw) return '~45 min';
    const orderTime = new Date(raw as string);
    if (isNaN(orderTime.getTime())) return '~45 min';
    return fmt(new Date(orderTime.getTime() + 45 * 60_000));
  }

  /** Restaurant name: prefers delivery.restaurantId (always available after backend fix),
   *  falls back to order.restaurantId, then restaurantService cache */
  pickupRestaurant(view: AgentOrderView): string {
    const rid = view.delivery.restaurantId ?? view.order?.restaurantId;
    return rid ? this.restaurantService.getName(rid) : '—';
  }

  sharingLocationFor = signal<number | null>(null);
  locationError      = signal('');
  private watchId?: number;

  private agentId = '';

  ngOnInit() {
    this.restaurantService.loadNames();
    this.agentId = localStorage.getItem('customerId') || '';
    if (!this.agentId) {
      this.error.set('Agent ID not found. Please log in again.');
      this.loadingMine.set(false);
      this.loadingAvailable.set(false);
      return;
    }

    // Check approval status — if profile fetch fails, fail-open so agents aren't locked out by network issues
    this.customerService.getMyProfile().pipe(catchError(() => of(null))).subscribe(profile => {
      const isApproved = profile?.approved !== false;
      this.approved.set(isApproved);

      if (!isApproved) {
        this.loadingMine.set(false);
        this.loadingAvailable.set(false);
        return;
      }

      this.loadMyDeliveries();
      this.loadAvailableOrders();
      this.clockTick = setInterval(() => this.cdr.markForCheck(), 30_000);
    });
  }

  // ── Available Orders ─────────────────────────────────────────────────────

  loadAvailableOrders() {
    this.loadingAvailable.set(true);
    this.error.set('');
    this.orderService.getAllOrdersAdmin()
      .pipe(catchError(err => {
        const msg = err?.error?.message || err?.message || `Error ${err?.status || ''}`;
        this.error.set(`Could not load available orders: ${msg}`);
        this.loadingAvailable.set(false);
        return of([]);
      }))
      .subscribe((orders: OrderResponse[]) => {
        // Cache all fetched orders so My Deliveries can resolve names even if APIs fail
        orders.forEach(o => this.cacheOrderMeta(o));
        // Show ACCEPTED + PREPARING orders — confirmed by restaurant, waiting for delivery agent
        const ready = orders.filter(o =>
          o.status === 'PREPARING' || o.status === 'ACCEPTED'
        );
        // Exclude orders already handled by this agent (including delivered ones)
        this.availableOrders.set(ready.filter(o => !this.allHandledOrderIds.has(o.orderId)));
        this.loadingAvailable.set(false);
      });
  }

  acceptOrder(order: OrderResponse) {
    this.error.set('');
    this.acceptSuccess.set('');
    this.acceptingId.set(order.orderId);

    const eta = new Date();
    eta.setMinutes(eta.getMinutes() + this.getEta(order.orderId));
    const etaIso = eta.toISOString().slice(0, 19);

    this.deliveryService.createDelivery({
      orderId:                order.orderId,
      agentId:                this.agentId,
      estimatedTimeOfArrival: etaIso,
      restaurantId:           order.restaurantId,
      customerName:           order.customerName,
      deliveryAddress:        order.deliveryAddress,
      pincode:                order.pincode,
      orderCreatedAt:         order.createdAt,
    }).pipe(catchError(err => {
      this.error.set(err.error?.message || err.error?.error || 'Could not accept order — it may already be taken.');
      this.acceptingId.set(null);
      return of(null);
    })).subscribe(delivery => {
      if (!delivery) return;
      this.acceptingId.set(null);
      this.acceptSuccess.set(`Order #${order.orderId} accepted! Head to the restaurant for pickup.`);
      setTimeout(() => this.acceptSuccess.set(''), 5000);

      // Cache order details so restaurant name persists across page reloads
      this.cacheOrderMeta(order);

      // Mark as handled so it never reappears in available list (even after delivery)
      this.allHandledOrderIds.add(order.orderId);

      // Remove from available list and add to my deliveries
      this.availableOrders.update(list => list.filter(o => o.orderId !== order.orderId));
      this.agentOrders.update(list => [{ delivery, order }, ...list]);

      // Switch to My Deliveries tab to show the newly accepted order
      this.activeTab.set('my-deliveries');
    });
  }

  // ── My Deliveries ────────────────────────────────────────────────────────

  loadMyDeliveries() {
    this.loadingMine.set(true);

    forkJoin({
      deliveries: this.deliveryService.getDeliveriesByAgent(this.agentId)
        .pipe(catchError(() => { this.error.set('Failed to load your deliveries.'); return of([]); })),
      allOrders: this.orderService.getAllOrdersAdmin()
        .pipe(catchError(() => of([] as OrderResponse[])))
    }).pipe(
      switchMap(({ deliveries, allOrders }) => {
        // Tier 1: bulk fetch — cache every order we got and build lookup map
        const orderMap = new Map<number, OrderResponse>();
        allOrders.forEach(o => { orderMap.set(Number(o.orderId), o); this.cacheOrderMeta(o); });

        // Tier 2: any delivery whose order isn't in the bulk → individual fetch
        const missing = deliveries.filter(d => !orderMap.has(Number(d.orderId)));
        if (missing.length === 0) return of({ deliveries, orderMap });

        return forkJoin(
          missing.map(d =>
            this.orderService.getOrderById(Number(d.orderId)).pipe(
              tap(o => this.cacheOrderMeta(o)),
              // Tier 3: API failed → try localStorage cache
              catchError(() => of(this.getOrderMetaFromCache(Number(d.orderId))))
            )
          )
        ).pipe(map(orders => {
          orders.forEach(o => { if (o) orderMap.set(Number(o.orderId), o); });
          return { deliveries, orderMap };
        }));
      })
    ).subscribe(({ deliveries, orderMap }) => {
      // Track ALL order IDs ever handled (including DELIVERED) so they never re-appear
      deliveries.forEach(d => this.allHandledOrderIds.add(Number(d.orderId)));

      const allViews: AgentOrderView[] = deliveries
        .map(d => ({ delivery: d, order: orderMap.get(Number(d.orderId)) ?? null }))
        .filter(v => v.order?.status !== 'CANCELLED');

      // Split: active deliveries vs completed (DELIVERED)
      const activeViews    = allViews.filter(v => v.delivery.status !== 'DELIVERED');
      const completedViews = allViews
        .filter(v => v.delivery.status === 'DELIVERED')
        .sort((a, b) => new Date(b.delivery.updatedAt).getTime() - new Date(a.delivery.updatedAt).getTime());

      this.agentOrders.set(activeViews);
      this.completedOrders.set(completedViews);
      this.loadingMine.set(false);

      this.availableOrders.update(list => list.filter(o => !this.allHandledOrderIds.has(Number(o.orderId))));
      this.restoreLocationSharing(activeViews);
    });
  }

  /** Persist key order fields to localStorage so data survives page reloads */
  private cacheOrderMeta(order: OrderResponse) {
    try {
      // Merge with existing cache so we never overwrite non-null fields with null
      const existing = this.getRawCache(order.orderId);
      localStorage.setItem(`hh_order_meta_${order.orderId}`, JSON.stringify({
        ...existing,
        orderId:         order.orderId,
        restaurantId:    order.restaurantId    ?? existing?.restaurantId,
        createdAt:       order.createdAt       ?? existing?.createdAt,
        totalAmount:     order.totalAmount     ?? existing?.totalAmount,
        customerName:    order.customerName    || existing?.customerName,
        deliveryAddress: order.deliveryAddress || existing?.deliveryAddress,
        pincode:         order.pincode         || existing?.pincode,
      }));
    } catch {}
  }

  private getRawCache(orderId: number): any {
    try { return JSON.parse(localStorage.getItem(`hh_order_meta_${orderId}`) || 'null'); }
    catch { return null; }
  }

  /** Reconstruct a minimal OrderResponse from localStorage when APIs fail */
  private getOrderMetaFromCache(orderId: number): OrderResponse | null {
    try {
      const m = this.getRawCache(orderId);
      if (!m) return null;
      return {
        orderId: m.orderId, restaurantId: m.restaurantId,
        createdAt: m.createdAt, totalAmount: m.totalAmount,
        customerName: m.customerName, deliveryAddress: m.deliveryAddress,
        pincode: m.pincode,
        customerId: '', status: 'PREPARING',
        subtotal: 0, discountAmount: 0, sgst: 0, cgst: 0, deliveryCharge: 0
      } as OrderResponse;
    } catch { return null; }
  }

  /** Customer name — prefers delivery record (always available), falls back to order */
  customerLabel(view: AgentOrderView): string {
    return view.delivery.customerName
      || view.order?.customerName
      || '—';
  }

  /** Delivery address — prefers delivery record, falls back to order */
  deliveryAddress(view: AgentOrderView): string {
    const addr = view.delivery.deliveryAddress || view.order?.deliveryAddress;
    const pin  = view.delivery.pincode         || view.order?.pincode;
    if (addr && pin) return `${addr} — ${pin}`;
    if (addr) return addr;
    return '—';
  }

  /** Total order value earned across all completed deliveries */
  get totalEarnings(): number {
    return this.completedOrders()
      .reduce((sum, v) => sum + (v.order?.totalAmount ?? 0), 0);
  }

  /** Delivered-at time from delivery.updatedAt */
  deliveredAt(view: AgentOrderView): string {
    const ts = view.delivery.updatedAt;
    if (!ts) return '—';
    const d = new Date(ts);
    return isNaN(d.getTime()) ? '—'
      : d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' })
        + ' · '
        + d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: true });
  }

  // ── Status helpers ───────────────────────────────────────────────────────

  deliveryStatusClass(status: string): string {
    const map: Record<string, string> = {
      ASSIGNED:        'primary',
      PICKED_UP:       'accent',
      OUT_FOR_DELIVERY:'warning',
      DELIVERED:       'success'
    };
    return map[status] || 'secondary';
  }

  deliveryStatusLabel(status: string): string {
    return status.replace(/_/g, ' ');
  }

  orderStatusClass(status: string): string {
    const map: Record<string, string> = {
      PENDING: 'warning', ACCEPTED: 'primary',
      PREPARING: 'accent', DELIVERED: 'success', CANCELLED: 'error'
    };
    return map[status] || 'secondary';
  }

  // ── Status transitions ───────────────────────────────────────────────────

  markPickedUp(view: AgentOrderView) {
    this.deliveryService.updateStatus(view.delivery.orderId, { status: 'PICKED_UP' })
      .pipe(catchError(() => of(null)))
      .subscribe(updated => {
        if (updated) {
          this.agentOrders.update(list =>
            list.map(v => v.delivery.orderId === view.delivery.orderId
              ? { ...v, delivery: { ...v.delivery, status: 'PICKED_UP' } }
              : v)
          );
        }
      });
  }

  markOutForDelivery(view: AgentOrderView) {
    this.deliveryService.updateStatus(view.delivery.orderId, { status: 'OUT_FOR_DELIVERY' })
      .pipe(catchError(() => of(null)))
      .subscribe(updated => {
        if (updated) {
          this.agentOrders.update(list =>
            list.map(v => v.delivery.orderId === view.delivery.orderId
              ? { ...v, delivery: { ...v.delivery, status: 'OUT_FOR_DELIVERY' } }
              : v)
          );
        }
      });
  }

  // ── Live location sharing ────────────────────────────────────────────────

  private restoreLocationSharing(views: AgentOrderView[]) {
    const stored = sessionStorage.getItem(LOCATION_SESSION_KEY);
    if (!stored) return;
    const orderId = Number(stored);
    if (views.some(v => v.delivery.orderId === orderId)) {
      this.startSharingLocation(orderId);
    } else {
      sessionStorage.removeItem(LOCATION_SESSION_KEY);
    }
  }

  startSharingLocation(orderId: number) {
    if (!navigator.geolocation) {
      this.locationError.set('Geolocation is not supported by your browser');
      return;
    }
    if (this.watchId !== undefined) {
      navigator.geolocation.clearWatch(this.watchId);
      this.watchId = undefined;
    }
    this.locationError.set('');
    this.sharingLocationFor.set(orderId);
    sessionStorage.setItem(LOCATION_SESSION_KEY, String(orderId));
    this.watchId = navigator.geolocation.watchPosition(
      (pos) => {
        const { latitude: lat, longitude: lng } = pos.coords;
        this.deliveryService.updateLocation(orderId, lat, lng).subscribe();
      },
      () => this.locationError.set('Unable to get GPS. Check browser permissions.'),
      { enableHighAccuracy: true, maximumAge: 5000 }
    );
  }

  stopSharingLocation() {
    if (this.watchId !== undefined) {
      navigator.geolocation.clearWatch(this.watchId);
      this.watchId = undefined;
    }
    this.sharingLocationFor.set(null);
    sessionStorage.removeItem(LOCATION_SESSION_KEY);
  }

  ngOnDestroy() {
    if (this.watchId !== undefined) {
      navigator.geolocation.clearWatch(this.watchId);
      this.watchId = undefined;
    }
    clearInterval(this.clockTick);
  }
}