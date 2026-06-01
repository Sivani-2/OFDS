import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { CustomerService } from '../../core/services/customer.service';
import { AuthService } from '../../core/services/auth.service';
import { CustomerProfileResponse } from '../../core/models/customer.model';

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, NavbarComponent],
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.css'
})
export class ProfileComponent implements OnInit {
  private fb = inject(FormBuilder);
  private customerService = inject(CustomerService);
  private auth = inject(AuthService);

  profile = signal<CustomerProfileResponse | null>(null);
  loading = signal(false);
  editing = signal(false);
  success = signal('');
  error = signal('');

  form = this.fb.group({
    name:    ['', Validators.required],
    phone:   ['', [Validators.required, Validators.pattern(/^[6-9]\d{9}$/)]],
    address: ['']
  });

  ngOnInit() {
    this.customerService.getMyProfile().subscribe({
      next: (p) => {
        this.profile.set(p);
        this.form.patchValue({
          name:    p.name    || '',
          phone:   p.phone   || '',
          address: p.address || ''
        });
      },
      error: () => this.error.set('Failed to load profile. Please try again.')
    });
  }

  get roleLabel(): string {
    const role = this.profile()?.role ?? this.auth.getRole() ?? '';
    const map: Record<string, string> = {
      CUSTOMER:         'Customer',
      RESTAURANT_OWNER: 'Restaurant Owner',
      DELIVERY_AGENT:   'Delivery Agent',
      ADMIN:            'Admin'
    };
    return map[role] ?? role;
  }

  get roleBadgeClass(): string {
    const role = this.profile()?.role ?? this.auth.getRole() ?? '';
    const map: Record<string, string> = {
      CUSTOMER:         'badge-primary',
      RESTAURANT_OWNER: 'badge-success',
      DELIVERY_AGENT:   'badge-warning',
      ADMIN:            'badge-error'
    };
    return map[role] ?? 'badge-primary';
  }

  startEdit() {
    const p = this.profile();
    if (p) {
      this.form.patchValue({
        name:    p.name    || '',
        phone:   p.phone   || '',
        address: p.address || ''
      });
    }
    this.error.set('');
    this.success.set('');
    this.editing.set(true);
  }

  cancelEdit() {
    this.editing.set(false);
    this.error.set('');
  }

  save() {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Please fix the errors above before saving.');
      return;
    }
    this.loading.set(true);
    this.error.set('');
    const val = this.form.value;
    const payload = {
      name:    val.name    || '',
      phone:   val.phone   || '',
      address: val.address || ''
    };
    this.customerService.updateProfile(payload).subscribe({
      next: (p) => {
        // Always reflect what was sent — backend PUT may not echo back all updated fields
        this.profile.update(current => ({
          ...(current ?? p),
          ...p,
          name:    payload.name,
          phone:   payload.phone,
          address: payload.address
        }));
        this.loading.set(false);
        this.editing.set(false);
        this.success.set('Profile updated successfully!');
        localStorage.setItem('userName', payload.name);
        setTimeout(() => this.success.set(''), 4000);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(err?.error?.message || 'Failed to update profile. Please try again.');
      }
    });
  }

  logout() { this.auth.logout(); }
}
