import { Injectable, inject, signal, computed } from '@angular/core';
import { MenuResponseDTO } from '../models/menu.model';
import { CartItem } from '../models/order.model';
import { NotificationService } from './notification.service';

const CART_KEY_PREFIX = 'foodexpress_cart_';

@Injectable({ providedIn: 'root' })
export class CartService {
  private ns = inject(NotificationService);

  /**
   * Cart key is scoped to the logged-in user's customerId.
   * Different users on the same browser have completely independent carts.
   * When not logged in, key is 'foodexpress_cart_' — items stay in memory only.
   */
  private get cartKey(): string {
    return `${CART_KEY_PREFIX}${localStorage.getItem('customerId') || ''}`;
  }

  /** Restore cart from localStorage on service creation (survives page refresh) */
  private items = signal<CartItem[]>(this.loadFromStorage());

  cartItems = this.items.asReadonly();

  totalItems = computed(() => this.items().reduce((sum, i) => sum + i.quantity, 0));

  totalPrice = computed(() => this.items().reduce((sum, i) => sum + i.item.price * i.quantity, 0));

  restaurantId = computed(() => this.items().length > 0 ? this.items()[0].item.restaurantId : null);

  addItem(item: MenuResponseDTO): void {
    const current = this.items();
    if (current.length > 0 && current[0].item.restaurantId !== item.restaurantId) {
      if (!confirm('Adding from a different restaurant will clear your cart. Continue?')) return;
      this.setAndPersist([]);
    }
    const existing = this.items().find(i => i.item.itemId === item.itemId);
    if (existing) {
      this.setAndPersist(this.items().map(i => i.item.itemId === item.itemId ? { ...i, quantity: i.quantity + 1 } : i));
      this.ns.show(`${item.name} quantity updated in cart 🛒`, 'success', 2000);
    } else {
      this.setAndPersist([...this.items(), { item, quantity: 1 }]);
      this.ns.show(`${item.name} added to cart 🛒`, 'success', 2000);
    }
  }

  removeItem(itemId: number): void {
    this.setAndPersist(this.items().filter(i => i.item.itemId !== itemId));
  }

  updateQuantity(itemId: number, quantity: number): void {
    if (quantity <= 0) { this.removeItem(itemId); return; }
    this.setAndPersist(this.items().map(i => i.item.itemId === itemId ? { ...i, quantity } : i));
  }

  clearCart(): void {
    this.setAndPersist([]);
  }

  /**
   * Called by AuthService after login — reloads cart from the
   * newly logged-in user's scoped localStorage key into the signal.
   */
  loadForUser(): void {
    this.items.set(this.loadFromStorage());
  }

  // ── Private helpers ────────────────────────────────────────

  /** Update signal AND write to localStorage atomically */
  private setAndPersist(items: CartItem[]): void {
    this.items.set(items);
    try {
      if (items.length > 0) {
        localStorage.setItem(this.cartKey, JSON.stringify(items));
      } else {
        localStorage.removeItem(this.cartKey);
      }
    } catch {
      // Storage quota exceeded or private browsing — silently ignore
    }
  }

  /** Read persisted cart from localStorage; returns [] on any error */
  private loadFromStorage(): CartItem[] {
    try {
      const raw = localStorage.getItem(this.cartKey);
      if (!raw) return [];
      const parsed: CartItem[] = JSON.parse(raw);
      // Validate basic shape to avoid crashes from stale/corrupt data
      if (!Array.isArray(parsed)) return [];
      return parsed.filter(entry =>
        entry && entry.item && typeof entry.item.itemId === 'number' && typeof entry.quantity === 'number'
      );
    } catch {
      return [];
    }
  }
}
