import { Component, inject, signal, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { DeliveryService } from '../../core/services/delivery.service';
import { OrderService } from '../../core/services/order.service';
import { catchError } from 'rxjs/operators';
import { of } from 'rxjs';

@Component({
  selector: 'app-otp-verification',
  standalone: true,
  imports: [CommonModule, FormsModule, NavbarComponent],
  templateUrl: './otp-verification.component.html',
  styleUrl: './otp-verification.component.css'
})
export class OtpVerificationComponent implements OnInit {
  private route           = inject(ActivatedRoute);
  private router          = inject(Router);
  private deliveryService = inject(DeliveryService);
  private orderService    = inject(OrderService);

  orderId  = signal(0);
  otpCode  = '';
  loading  = signal(false);
  error    = signal('');
  success  = signal(false);

  ngOnInit() {
    this.orderId.set(Number(this.route.snapshot.paramMap.get('orderId')));
  }

  verifyAndDeliver() {
    const otp = this.otpCode.trim();
    if (!otp) { this.error.set('Please enter the 6-digit OTP from the customer.'); return; }
    if (otp.length !== 6) { this.error.set('OTP must be exactly 6 digits.'); return; }

    this.error.set('');
    this.loading.set(true);
    const orderId = this.orderId();

    // Step 1: Mark DELIVERY record as DELIVERED (validates OTP on backend)
    this.deliveryService.updateStatus(orderId, { status: 'DELIVERED', otp })
      .pipe(catchError(err => {
        const msg = err.error?.message || err.error?.error || 'OTP verification failed. Please check the code and try again.';
        this.error.set(msg);
        this.loading.set(false);
        return of(null);
      }))
      .subscribe(deliveryResult => {
        if (!deliveryResult) return; // OTP failed — error already shown

        // Step 2: Also update ORDER status to DELIVERED so it reflects everywhere:
        // customer order history, restaurant dashboard, admin panel, order tracking
        this.orderService.updateOrderStatus(orderId, 'DELIVERED')
          .pipe(catchError(() => of(null))) // best-effort — delivery already confirmed
          .subscribe(() => {
            this.success.set(true);
            this.loading.set(false);
            setTimeout(() => this.router.navigate(['/delivery/orders']), 2500);
          });
      });
  }
}
