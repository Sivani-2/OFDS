import { Component, inject, signal, OnInit, OnDestroy } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { AppDatePipe } from '../../shared/pipes/app-date.pipe';
import { MenuService } from '../../core/services/menu.service';
import { OrderService } from '../../core/services/order.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { OrderResponse, OrderItemResponse } from '../../core/models/order.model';
import { MenuResponseDTO } from '../../core/models/menu.model';
import { catchError, forkJoin, interval, of, Subscription } from 'rxjs';
import { switchMap } from 'rxjs/operators';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, CommonModule, FormsModule, NavbarComponent, AppDatePipe],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit, OnDestroy {
  private orderService      = inject(OrderService);
  private menuService       = inject(MenuService);
  private restaurantService = inject(RestaurantService);

  restaurantId      = signal<number>(0);
  loading           = signal(true);
  error             = signal('');

  /** No restaurant registered yet — show creation form */
  showCreateForm    = signal(false);
  /** Restaurant registered but awaiting admin approval */
  restaurantPending = signal(false);

  // ── Create restaurant form fields ────────────────────────────────────────
  createName        = '';
  createDescription = '';
  createAddress     = '';
  createPincode     = '';
  createCuisineType = '';
  createImageUrl    = '';
  createOpeningTime = '09:00';
  createClosingTime = '22:00';
  creating          = signal(false);

  recentOrders = signal<OrderResponse[]>([]);
  menuItems    = signal<MenuResponseDTO[]>([]);
  orderItems   = signal<Record<number, OrderItemResponse[]>>({});
  private pollSub?: Subscription;

  itemSummary(orderId: number): string {
    const items = this.orderItems()[orderId];
    if (!items || items.length === 0) return '—';
    return items.map(i => `${i.itemName} ×${i.quantity}`).join(', ');
  }

  private get cacheKey(): string {
    return `restaurantId_${localStorage.getItem('customerId') || 'unknown'}`;
  }

  get totalRevenue(): string {
    const sum = this.recentOrders()
      .filter(o => o.status === 'DELIVERED')
      .reduce((s, o) => s + (o.totalAmount ?? 0), 0);
    return sum.toFixed(2);
  }

  get pendingCount() {
    return this.recentOrders().filter(o => o.status === 'PENDING').length;
  }

  ngOnInit() {
    this.restaurantService.loadNames();
    this.resolveRestaurant();
  }

  // ── Restaurant resolution ────────────────────────────────────────────────

  private resolveRestaurant() {
    this.loading.set(true);
    const ownerId = (localStorage.getItem('customerId') || '').trim();

    let notFound = false;
    this.restaurantService.getMyRestaurant(ownerId)
      .pipe(
        catchError(err => {
          // 404 = genuinely no restaurant for this owner → show create form, never load stale data
          if (err.status === 404) notFound = true;
          return of(null);
        })
      )
      .subscribe(r => {
        if (r) {
          localStorage.setItem(this.cacheKey, String(r.restaurantId));
          localStorage.setItem('restaurantId', String(r.restaurantId));
          this.restaurantId.set(r.restaurantId);

          if (!r.approved) {
            this.restaurantPending.set(true);
            this.loading.set(false);
            return;
          }
          this.loadData(r.restaurantId);
        } else if (notFound) {
          // Backend confirmed no restaurant exists for this owner
          localStorage.removeItem('restaurantId');
          localStorage.removeItem(this.cacheKey);
          this.loading.set(false);
          this.showCreateForm.set(true);
        } else {
          // Network / server error — use per-owner cache as safety net so
          // existing approved owners aren't locked out on transient failures
          const cached = Number(localStorage.getItem(this.cacheKey) || '0');
          if (cached > 0) {
            localStorage.setItem('restaurantId', String(cached));
            this.restaurantId.set(cached);
            this.loadData(cached);
          } else {
            localStorage.removeItem('restaurantId');
            this.loading.set(false);
            this.showCreateForm.set(true);
          }
        }
      });
  }

  checkApprovalStatus() {
    this.restaurantPending.set(false);
    this.resolveRestaurant();
  }

  // ── Create restaurant ────────────────────────────────────────────────────

  createRestaurant() {
    if (!this.createName.trim()) { this.error.set('Restaurant name is required.'); return; }
    if (!this.createAddress.trim()) { this.error.set('Address is required.'); return; }
    if (!this.createPincode.trim()) { this.error.set('Pincode is required.'); return; }

    this.error.set('');
    this.creating.set(true);
    const ownerId = localStorage.getItem('customerId') || '';

    this.restaurantService.createRestaurant({
      name:        this.createName.trim(),
      description: this.createDescription.trim(),
      address:     this.createAddress.trim(),
      pincode:     this.createPincode.trim(),
      cuisineType: this.createCuisineType.trim(),
      imageUrl:    this.createImageUrl.trim(),
      openingTime: this.createOpeningTime,
      closingTime: this.createClosingTime,
      ownerId
    }).pipe(catchError(err => {
      this.error.set(err.error?.message || 'Failed to register restaurant. Please try again.');
      this.creating.set(false);
      return of(null);
    })).subscribe(r => {
      if (r) {
        // Cache the new restaurantId immediately — even while pending —
        // so menu-management and order-management use the correct restaurant
        // and don't fall back to a stale ID from a previous owner's session
        localStorage.setItem(this.cacheKey, String(r.restaurantId));
        localStorage.setItem('restaurantId', String(r.restaurantId));
        this.restaurantId.set(r.restaurantId);
        this.creating.set(false);
        this.showCreateForm.set(false);
        this.restaurantPending.set(true); // awaiting admin approval
      }
    });
  }

  // ── Load dashboard data ──────────────────────────────────────────────────

  loadData(id: number) {
    forkJoin({
      orders: this.orderService.getOrdersByRestaurant(id).pipe(catchError(() => of([]))),
      menu:   this.menuService.getMenuByRestaurant(id).pipe(catchError(() => of({ content: [] })))
    }).subscribe(({ orders, menu }) => {
      this.recentOrders.set(orders as OrderResponse[]);
      this.menuItems.set((menu as any).content ?? []);
      this.loading.set(false);

      const top10 = (orders as OrderResponse[]).slice(0, 10);
      if (top10.length > 0) {
        const fetches: Record<string, any> = {};
        top10.forEach(o => {
          fetches[o.orderId] = this.orderService.getOrderItems(o.orderId)
            .pipe(catchError(() => of([] as OrderItemResponse[])));
        });
        forkJoin(fetches).subscribe(results => {
          const map: Record<number, OrderItemResponse[]> = {};
          Object.entries(results).forEach(([id, items]) => { map[Number(id)] = items as OrderItemResponse[]; });
          this.orderItems.set(map);
        });
      }
    });

    this.pollSub = interval(20_000).pipe(
      switchMap(() => this.orderService.getOrdersByRestaurant(id).pipe(catchError(() => of(null))))
    ).subscribe(orders => {
      if (orders) this.recentOrders.set(orders as OrderResponse[]);
    });
  }

  ngOnDestroy() { this.pollSub?.unsubscribe(); }

  statusClass(status: string) {
    const map: Record<string, string> = {
      PENDING: 'warning', ACCEPTED: 'primary',
      PREPARING: 'accent', DELIVERED: 'success', CANCELLED: 'error'
    };
    return map[status] || 'secondary';
  }
}
