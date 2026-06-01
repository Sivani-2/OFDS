import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { CustomerService } from '../../core/services/customer.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { CustomerProfileResponse, UpdateProfileRequest } from '../../core/models/customer.model';
import { Restaurant } from '../../core/models/restaurant.model';
import { catchError, forkJoin, of } from 'rxjs';

@Component({
  selector: 'app-user-management',
  standalone: true,
  imports: [CommonModule, FormsModule, NavbarComponent],
  templateUrl: './user-management.component.html',
  styleUrl: './user-management.component.css'
})
export class UserManagementComponent implements OnInit {
  private customerService  = inject(CustomerService);
  private restaurantService = inject(RestaurantService);

  allUsers    = signal<CustomerProfileResponse[]>([]);
  loading     = signal(true);
  actionError = signal('');

  /** ownerId → pending Restaurant — for showing badge in Users table */
  private pendingRestaurantMap: Record<string, Restaurant> = {};

  searchQuery = '';
  roleFilter  = 'ALL';
  roles = ['ALL', 'CUSTOMER', 'RESTAURANT_OWNER', 'DELIVERY_AGENT', 'ADMIN'];

  // ── Edit modal ───────────────────────────────────────────────────────────
  editUser    = signal<CustomerProfileResponse | null>(null);
  editName    = '';
  editPhone   = '';
  editAddress = '';
  editSaving  = signal(false);

  get filteredUsers() {
    let users = this.allUsers();
    if (this.roleFilter !== 'ALL') users = users.filter(u => u.role === this.roleFilter);
    if (this.searchQuery.trim()) {
      const q = this.searchQuery.toLowerCase();
      users = users.filter(u =>
        u.name?.toLowerCase().includes(q) || u.email?.toLowerCase().includes(q)
      );
    }
    return users;
  }

  ngOnInit() {
    this.loadUsers();
  }

  loadUsers() {
    this.loading.set(true);
    forkJoin({
      users:   this.customerService.getAllCustomers(),
      pending: this.restaurantService.getPendingRestaurants().pipe(catchError(() => of([])))
    }).subscribe({
      next: ({ users, pending }) => {
        this.allUsers.set(users);
        const map: Record<string, Restaurant> = {};
        (pending as Restaurant[]).forEach(r => { map[r.ownerId] = r; });
        this.pendingRestaurantMap = map;
        this.loading.set(false);
      },
      error: () => this.loading.set(false)
    });
  }

  /** Returns the pending Restaurant for this user, or null if none */
  pendingRestaurantFor(user: CustomerProfileResponse): Restaurant | null {
    if (user.role !== 'RESTAURANT_OWNER') return null;
    return this.pendingRestaurantMap[user.customerId] ?? null;
  }

  roleClass(role: string): string {
    const map: Record<string, string> = {
      CUSTOMER:         'primary',
      RESTAURANT_OWNER: 'warning',
      DELIVERY_AGENT:   'success',
      ADMIN:            'secondary'
    };
    return map[role] || 'secondary';
  }

  // ── Delete (soft-deactivate) ─────────────────────────────────────────────
  deleteUser(user: CustomerProfileResponse) {
    if (!confirm(`Deactivate "${user.name || user.email}"? They will no longer be able to log in.`)) return;
    this.actionError.set('');
    this.customerService.deleteUserByAdmin(user.customerId).subscribe({
      next: () => {
        // Update the local list — mark as inactive instead of removing
        this.allUsers.update(users =>
          users.map(u => u.customerId === user.customerId ? { ...u, active: false } : u)
        );
      },
      error: () => this.actionError.set('Failed to deactivate user. Please try again.')
    });
  }

  // ── Approve delivery agent ───────────────────────────────────────────────
  approveAgent(user: CustomerProfileResponse) {
    if (!confirm(`Approve "${user.name || user.email}" as a delivery agent? They will be able to accept orders.`)) return;
    this.actionError.set('');
    this.customerService.approveAgentByAdmin(user.customerId).subscribe({
      next: () => {
        this.allUsers.update(users =>
          users.map(u => u.customerId === user.customerId ? { ...u, approved: true } : u)
        );
      },
      error: () => this.actionError.set('Failed to approve agent. Please try again.')
    });
  }

  // ── Approve restaurant owner's restaurant ───────────────────────────────
  approveRestaurantOwner(user: CustomerProfileResponse, restaurant: Restaurant) {
    if (!confirm(`Approve "${restaurant.name}" (owned by ${user.name || user.email})?`)) return;
    this.actionError.set('');
    this.restaurantService.approveRestaurant(restaurant.restaurantId).subscribe({
      next: () => {
        delete this.pendingRestaurantMap[user.customerId];
        // Refresh the map reference so Angular detects the change
        this.pendingRestaurantMap = { ...this.pendingRestaurantMap };
      },
      error: () => this.actionError.set('Failed to approve restaurant. Please try again.')
    });
  }

  // ── Reactivate ───────────────────────────────────────────────────────────
  reactivateUser(user: CustomerProfileResponse) {
    if (!confirm(`Reactivate "${user.name || user.email}"? They will be able to log in again.`)) return;
    this.actionError.set('');
    this.customerService.reactivateUserByAdmin(user.customerId).subscribe({
      next: () => {
        this.allUsers.update(users =>
          users.map(u => u.customerId === user.customerId ? { ...u, active: true } : u)
        );
      },
      error: () => this.actionError.set('Failed to reactivate user. Please try again.')
    });
  }

  // ── Open edit modal ──────────────────────────────────────────────────────
  openEdit(user: CustomerProfileResponse) {
    this.editUser.set(user);
    this.editName    = user.name    || '';
    this.editPhone   = user.phone   || '';
    this.editAddress = user.address || '';
    this.actionError.set('');
  }

  closeEdit() {
    this.editUser.set(null);
  }

  saveEdit() {
    const user = this.editUser();
    if (!user) return;
    this.editSaving.set(true);
    this.actionError.set('');

    const request: UpdateProfileRequest = {
      name:    this.editName,
      phone:   this.editPhone,
      address: this.editAddress
    };

    this.customerService.updateUserByAdmin(user.customerId, request).subscribe({
      next: (updated) => {
        this.allUsers.update(users =>
          users.map(u => u.customerId === updated.customerId ? updated : u)
        );
        this.editSaving.set(false);
        this.closeEdit();
      },
      error: () => {
        this.actionError.set('Failed to update user. Please try again.');
        this.editSaving.set(false);
      }
    });
  }
}
