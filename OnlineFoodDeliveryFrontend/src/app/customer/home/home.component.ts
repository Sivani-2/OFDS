import { Component, inject, signal, OnInit } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { LoadingComponent } from '../../shared/components/loading/loading.component';
import { FoodCoverComponent } from '../../shared/components/food-cover/food-cover.component';
import { MenuService } from '../../core/services/menu.service';
import { MenuResponseDTO } from '../../core/models/menu.model';
import { CartService } from '../../core/services/cart.service';
import { RestaurantService } from '../../core/services/restaurant.service';

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [RouterLink, FormsModule, CommonModule, NavbarComponent, LoadingComponent, FoodCoverComponent],
  templateUrl: './home.component.html',
  styleUrl: './home.component.css'
})
export class HomeComponent implements OnInit {
  private menuService = inject(MenuService);
  private cart = inject(CartService);
  private router = inject(Router);
  restaurantService = inject(RestaurantService);

  loading = signal(false);
  popularItems = signal<MenuResponseDTO[]>([]);
  nearbyItems = signal<MenuResponseDTO[]>([]);
  searchQuery = '';

  ngOnInit() {
    this.restaurantService.loadNames();
    this.loadPopularItems();
  }

  loadPopularItems() {
    this.menuService.getPopularItems().subscribe({
      next: (items) => this.popularItems.set(items)
    });
  }

  loadNearbyItems(pincode: string) {
    this.loading.set(true);
    this.menuService.getNearbyMenu(pincode).subscribe({
      next: (items) => { this.nearbyItems.set(items); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  search() {
    if (this.searchQuery.trim()) {
      this.router.navigate(['/customer/restaurants'], { queryParams: { search: this.searchQuery } });
    }
  }

  addToCart(item: MenuResponseDTO) {
    this.cart.addItem(item);
  }

  get cartCount() { return this.cart.totalItems(); }

  readonly cuisineEmoji: Record<string, string> = {
    'Indian': '🍛', 'Italian': '🍕', 'Chinese': '🥡', 'Mexican': '🌮',
    'Thai': '🍜', 'Continental': '🍽️', 'South Indian': '🥘', 'North Indian': '🫕',
    'Biryani': '🍚', 'Burger': '🍔', 'Pizza': '🍕',
  };

  emojiFor(cuisine: string): string {
    return this.cuisineEmoji[cuisine] ?? '🍴';
  }

  get availableCuisines(): string[] {
    const all = [...this.popularItems(), ...this.nearbyItems()];
    return [...new Set(all.map(i => i.cuisineType).filter(Boolean))].sort().slice(0, 7);
  }
}
