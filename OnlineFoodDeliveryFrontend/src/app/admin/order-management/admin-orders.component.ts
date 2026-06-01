import { Component, inject, signal, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { OrderService } from '../../core/services/order.service';
import { DeliveryService } from '../../core/services/delivery.service';
import { CustomerService } from '../../core/services/customer.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { OrderResponse } from '../../core/models/order.model';
import { CustomerProfileResponse } from '../../core/models/customer.model';
import { catchError, forkJoin, interval, of, Subscription } from 'rxjs';
import { switchMap } from 'rxjs/operators';

@Component({
  selector: 'app-admin-orders',
  standalone: true,
  imports: [CommonModule, FormsModule, NavbarComponent],
  templateUrl: './admin-orders.component.html',
  styleUrl: './admin-orders.component.css'
})
export class AdminOrdersComponent implements OnInit, OnDestroy {
  private orderService    = inject(OrderService);
  private deliveryService = inject(DeliveryService);
  private customerService = inject(CustomerService);
  restaurantService       = inject(RestaurantService);

  orders            = signal<OrderResponse[]>([]);
  agents            = signal<CustomerProfileResponse[]>([]);
  customerNameMap   = signal<Record<string, string>>({});
  deliveryStatusMap = signal<Record<number, string>>({});
  loading           = signal(true);
  activeFilter      = signal('ALL');
  error             = signal('');
  success           = signal('');

  // Agent assignment state per order
  assigningMap: Record<number, string> = {};
  etaMap:       Record<number, string> = {};
  private pollSub?: Subscription;

  /** Resolve a customerId to a display name */
  customerName(customerId: string | number): string {
    const id = String(customerId);
    return this.customerNameMap()[id] || id.slice(0, 8) + '…';
  }

  /** True if a delivery agent has already accepted this order */
  isAgentAssigned(orderId: number): boolean {
    return !!this.deliveryStatusMap()[orderId];
  }

  /** Human-readable delivery status label */
  deliveryStatusLabel(orderId: number): string {
    const s = this.deliveryStatusMap()[orderId];
    const labels: Record<string, string> = {
      ASSIGNED:         '🚴 Agent Assigned',
      PICKED_UP:        '📦 Picked Up',
      OUT_FOR_DELIVERY: '🛵 Out for Delivery',
      DELIVERED:        '✅ Delivered',
    };
    return labels[s] || s;
  }

  readonly tabFilters = [
    { key: 'ALL',       label: 'All' },
    { key: 'PENDING',   label: '⏳ Pending' },
    { key: 'ACCEPTED',  label: '✓ Accepted' },
    { key: 'PREPARING', label: '👨‍🍳 Preparing' },
    { key: 'DELIVERED', label: '✅ Delivered' },
    { key: 'CANCELLED', label: '❌ Cancelled' },
  ];

  get filteredOrders(): OrderResponse[] {
    const f = this.activeFilter();
    if (f === 'ALL') return this.orders();
    return this.orders().filter(o => o.status === f);
  }

  tabCount(key: string): number {
    if (key === 'ALL') return this.orders().length;
    return this.orders().filter(o => o.status === key).length;
  }

  ngOnInit() {
    this.restaurantService.loadNames();
    forkJoin({
      orders:    this.orderService.getAllOrdersAdmin().pipe(catchError(() => of([]))),
      customers: this.customerService.getAllCustomers().pipe(catchError(() => of([]))),
    }).subscribe(({ orders, customers }) => {
      this.orders.set(orders);

      // Separate delivery agents for the assignment dropdown
      this.agents.set(customers.filter(c => c.role === 'DELIVERY_AGENT'));

      const nameMap: Record<string, string> = {};
      for (const c of customers) {
        if (c.customerId) {
          const id = String(c.customerId);
          nameMap[id] = c.name || c.email || id.slice(0, 8);
        }
      }
      this.customerNameMap.set(nameMap);

      if (orders.length === 0) {
        this.error.set('Could not load orders. Verify the backend is running.');
      }
      this.loading.set(false);

      // Fetch delivery status for PREPARING/DELIVERED orders
      const activeIds = orders
        .filter(o => o.status === 'PREPARING' || o.status === 'DELIVERED')
        .map(o => o.orderId);
      if (activeIds.length > 0) {
        this.fetchDeliveryStatuses(activeIds);
      }
    });

    // Poll orders every 15 s — reflects DELIVERED status set by delivery agent
    this.pollSub = interval(15_000).pipe(
      switchMap(() => this.orderService.getAllOrdersAdmin().pipe(catchError(() => of(null))))
    ).subscribe(orders => {
      if (!orders) return;
      this.orders.set(orders as OrderResponse[]);
      // Refresh delivery statuses for any order that is PREPARING or DELIVERED
      const activeIds = (orders as OrderResponse[])
        .filter(o => o.status === 'PREPARING' || o.status === 'DELIVERED')
        .map(o => o.orderId);
      if (activeIds.length > 0) this.fetchDeliveryStatuses(activeIds);
    });
  }

  ngOnDestroy() { this.pollSub?.unsubscribe(); }

  private fetchDeliveryStatuses(orderIds: number[]) {
    orderIds.forEach(orderId => {
      this.deliveryService.trackDelivery(orderId)
        .pipe(catchError(() => of(null)))
        .subscribe(delivery => {
          if (delivery) {
            this.deliveryStatusMap.update(m => ({ ...m, [orderId]: delivery.status }));
          }
        });
    });
  }

  /** Admin assigns a delivery agent to a PREPARING order */
  assignAgent(order: OrderResponse) {
    const agentId = this.assigningMap[order.orderId];
    if (!agentId) return;
    this.error.set('');

    let etaIso: string;
    const etaInput = this.etaMap[order.orderId];
    if (etaInput) {
      etaIso = new Date(etaInput).toISOString().slice(0, 19);
    } else {
      const d = new Date();
      d.setMinutes(d.getMinutes() + 45);
      etaIso = d.toISOString().slice(0, 19);
    }

    this.deliveryService.createDelivery({
      orderId:                order.orderId,
      agentId,
      estimatedTimeOfArrival: etaIso,
      restaurantId:           order.restaurantId,
      customerName:           order.customerName,
      deliveryAddress:        (order as any).deliveryAddress,
      pincode:                (order as any).pincode,
      orderCreatedAt:         order.createdAt,
    })
      .pipe(catchError(err => {
        this.error.set(err.error?.message || err.error?.error || 'Failed to assign agent.');
        return of(null);
      }))
      .subscribe(delivery => {
        if (delivery) {
          const agentName = this.agents().find(a => a.customerId === agentId)?.name || agentId;
          this.showSuccess(`✅ Agent "${agentName}" assigned to Order #${order.orderId}`);
          this.deliveryStatusMap.update(m => ({ ...m, [order.orderId]: 'ASSIGNED' }));
          delete this.assigningMap[order.orderId];
          delete this.etaMap[order.orderId];
        }
      });
  }

  private showSuccess(msg: string) {
    this.error.set('');
    this.success.set(msg);
    setTimeout(() => this.success.set(''), 4000);
  }

  statusClass(s: string): string {
    const m: Record<string, string> = {
      PENDING: 'warning', ACCEPTED: 'primary',
      PREPARING: 'accent', DELIVERED: 'success', CANCELLED: 'error'
    };
    return m[s] || 'secondary';
  }
}
