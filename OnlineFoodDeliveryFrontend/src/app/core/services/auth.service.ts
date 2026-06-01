import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthResponse, LoginRequest, RegisterRequest, RefreshTokenRequest } from '../models/auth.model';
import { CartService } from './cart.service';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);
  private cart = inject(CartService);
  private baseUrl = `${environment.apiUrl}/api/v1/auth`;

  private currentUserSubject = new BehaviorSubject<AuthResponse | null>(this.getStoredUser());
  currentUser$ = this.currentUserSubject.asObservable();

  constructor() {
    // One-time migration: remove keys written by older versions of the app
    this.clearPrefixedKeys('profile_pincode_');
    localStorage.removeItem('hasPlacedOrder');           // removed — now in-memory via OrderService
    this.clearPrefixedKeys('hasPlacedOrder_');           // removed — now in-memory via OrderService
    localStorage.removeItem('lastCustomerId');           // removed — cart now scoped by customerId
    localStorage.removeItem('foodexpress_cart');         // removed — replaced by foodexpress_cart_${customerId}

    // If no active session exists, wipe any leftover user data from a previous session
    // that was not cleaned up (e.g. tab closed without logout, token expired, etc.)
    // Cart is intentionally NOT cleared — same user logging back in should see their cart.
    if (!localStorage.getItem('accessToken')) {
      localStorage.removeItem('restaurantId');
      this.clearPrefixedKeys('restaurantId_');
      this.clearPrefixedKeys('restaurantPincode_');
      this.clearPrefixedKeys('hh_order_meta_');
      this.clearPrefixedKeys('hh_review_');
      this.clearPrefixedKeys('customCuisines_');
    }
  }

  register(request: RegisterRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.baseUrl}/register`, request).pipe(
      tap(response => this.storeAuth(response))
    );
  }

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.baseUrl}/login`, request).pipe(
      tap(response => this.storeAuth(response))
    );
  }

  refreshToken(): Observable<AuthResponse> {
    const refreshToken = localStorage.getItem('refreshToken');
    return this.http.post<AuthResponse>(`${this.baseUrl}/refresh-token`, { refreshToken }).pipe(
      tap(response => this.storeAuth(response))
    );
  }

  logout(): void {
    const token = this.getToken();
    if (token) {
      this.http.post(`${this.baseUrl}/logout`, {}, {
        headers: { Authorization: `Bearer ${token}` }
      }).subscribe();
    }
    this.clearAuth();
    this.router.navigate(['/login']);
  }

  getToken(): string | null {
    return localStorage.getItem('accessToken');
  }

  getRole(): string | null {
    return localStorage.getItem('role');
  }

  isLoggedIn(): boolean {
    return !!this.getToken();
  }

  getCurrentUser(): AuthResponse | null {
    return this.currentUserSubject.value;
  }

  private storeAuth(response: AuthResponse): void {
    const prevCustomerId = localStorage.getItem('customerId') || '';
    const nextCustomerId = String(response.customerId);

    // Different user logging in — clear all stale data left by the previous session
    // Cart is NOT cleared here — each user's cart is scoped to their own key in CartService
    if (prevCustomerId && prevCustomerId !== nextCustomerId) {
      localStorage.removeItem('restaurantId');
      localStorage.removeItem(`restaurantId_${prevCustomerId}`);
      localStorage.removeItem(`restaurantPincode_${prevCustomerId}`);
      this.clearPrefixedKeys('hh_order_meta_');
      this.clearPrefixedKeys('hh_review_');
      this.clearPrefixedKeys('customCuisines_');
    }

    localStorage.setItem('accessToken', response.accessToken);
    localStorage.setItem('refreshToken', response.refreshToken);
    localStorage.setItem('role', response.role);
    localStorage.setItem('customerId', nextCustomerId);
    localStorage.setItem('userName', response.name);
    this.currentUserSubject.next(response);
    // Reload cart from the new user's scoped key after customerId is set
    this.cart.loadForUser();
  }

  private clearAuth(): void {
    const customerId = localStorage.getItem('customerId') || '';
    localStorage.removeItem('accessToken');
    localStorage.removeItem('refreshToken');
    localStorage.removeItem('role');
    localStorage.removeItem('customerId');
    localStorage.removeItem('userName');
    // Clear shared restaurant key — the next user on this browser must not inherit stale data.
    // Per-owner keys are also cleared so the next login always re-fetches from the API.
    localStorage.removeItem('restaurantId');
    if (customerId) {
      localStorage.removeItem(`restaurantId_${customerId}`);
      localStorage.removeItem(`restaurantPincode_${customerId}`);
    }
    this.clearPrefixedKeys('hh_order_meta_');
    this.clearPrefixedKeys('hh_review_');
    this.clearPrefixedKeys('customCuisines_');
    // Cart intentionally kept — scoped to customerId in CartService, same user sees their cart on re-login
    this.currentUserSubject.next(null);
  }

  /** Remove all localStorage keys that start with the given prefix */
  private clearPrefixedKeys(prefix: string): void {
    Object.keys(localStorage)
      .filter(k => k.startsWith(prefix))
      .forEach(k => localStorage.removeItem(k));
  }

  private getStoredUser(): AuthResponse | null {
    const token = localStorage.getItem('accessToken');
    if (!token) return null;
    return {
      accessToken: token,
      refreshToken: localStorage.getItem('refreshToken') || '',
      role: localStorage.getItem('role') || '',
      customerId: localStorage.getItem('customerId') || '',
      name: localStorage.getItem('userName') || '',
      email: ''
    };
  }

  redirectBasedOnRole(): void {
    const role = this.getRole();
    switch (role) {
      case 'CUSTOMER': this.router.navigate(['/customer/home']); break;
      case 'RESTAURANT_OWNER': this.router.navigate(['/restaurant/dashboard']); break;
      case 'DELIVERY_AGENT': this.router.navigate(['/delivery/orders']); break;
      case 'ADMIN': this.router.navigate(['/admin/dashboard']); break;
      default: this.router.navigate(['/login']);
    }
  }
}
