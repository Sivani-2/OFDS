import { Component, inject, signal, OnInit } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { LoadingComponent } from '../../shared/components/loading/loading.component';
import { FoodCoverComponent } from '../../shared/components/food-cover/food-cover.component';
import { MenuService } from '../../core/services/menu.service';
import { CartService } from '../../core/services/cart.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { MenuResponseDTO, MenuFilterParams } from '../../core/models/menu.model';

@Component({
  selector: 'app-restaurant-listing',
  standalone: true,
  imports: [RouterLink, FormsModule, CommonModule, NavbarComponent, LoadingComponent, FoodCoverComponent],
  templateUrl: './restaurant-listing.component.html',
  styleUrl: './restaurant-listing.component.css'
})
export class RestaurantListingComponent implements OnInit {
  private menuService = inject(MenuService);
  private cart = inject(CartService);
  private route = inject(ActivatedRoute);
  restaurantService = inject(RestaurantService);

  loading = signal(false);
  allItems = signal<MenuResponseDTO[]>([]);
  filteredItems = signal<MenuResponseDTO[]>([]);

  filtersOpen = false;   // collapsed by default on mobile

  searchQuery = '';
  selectedCuisine = 'All';
  isVegOnly = false;
  minPrice: number | null = null;
  maxPrice: number | null = null;
  selectedRestaurantId: number | null = null;

  // Full predefined list + any extra cuisines found in the actual menu data
  private readonly allCuisineTypes = [
    'Indian', 'Chinese', 'Italian', 'Mexican', 'Thai',
    'Continental', 'South Indian', 'North Indian'
  ];
  cuisines: string[] = ['All'];

  get availableRestaurants(): { id: number; label: string }[] {
    const seen = new Set<number>();
    this.allItems().forEach(item => seen.add(item.restaurantId));
    return Array.from(seen)
      .map(id => ({ id, label: this.restaurantService.getName(id) }))
      .sort((a, b) => a.id - b.id);
  }

  ngOnInit() {
    this.route.queryParams.subscribe(params => {
      if (params['search']) this.searchQuery = params['search'];
      if (params['cuisine']) this.selectedCuisine = params['cuisine'];
      if (params['veg']) this.isVegOnly = true;
    });

    this.loadItems();
  }

  /** Load all available items for the pincode — no cuisine/veg/price sent to backend.
   *  All filtering is done client-side so the sidebar always works correctly. */
  loadItems() {
    this.loading.set(true);
    const filters: MenuFilterParams = { available: true };
    this.menuService.filterMenu(filters).subscribe({
      next: (items) => {
        this.allItems.set(items);
        this.restaurantService.loadNames();
        // Merge predefined list with any extra cuisines found in data
        const fromData = items.map(i => i.cuisineType).filter(Boolean);
        const merged = [...new Set([...this.allCuisineTypes, ...fromData])].sort();
        this.cuisines = ['All', ...merged];
        this.applyClientFilters();
        this.loading.set(false);
      },
      error: () => this.loading.set(false)
    });
  }

  /** All filtering is pure client-side — no extra HTTP calls needed. */
  applyClientFilters() {
    let items = this.allItems();

    // 1. Dish name search
    if (this.searchQuery.trim()) {
      const q = this.searchQuery.trim().toLowerCase();
      items = items.filter(i => i.name.toLowerCase().includes(q));
    }

    // 2. Cuisine filter — case-insensitive exact match against actual cuisineType field
    if (this.selectedCuisine && this.selectedCuisine !== 'All') {
      const c = this.selectedCuisine.toLowerCase();
      items = items.filter(i => (i.cuisineType ?? '').toLowerCase() === c);
    }

    // 3. Veg-only filter
    if (this.isVegOnly) {
      items = items.filter(i => (i.veg ?? i.isVeg) === true);
    }

    // 4. Price range
    if (this.minPrice != null && this.minPrice > 0) {
      items = items.filter(i => i.price >= this.minPrice!);
    }
    if (this.maxPrice != null && this.maxPrice > 0) {
      items = items.filter(i => i.price <= this.maxPrice!);
    }

    // 5. Restaurant filter
    if (this.selectedRestaurantId !== null) {
      items = items.filter(i => i.restaurantId === this.selectedRestaurantId);
    }

    this.filteredItems.set(items);
  }

  /** Alias kept so Apply Filters button still works (now client-side only). */
  applyFilters() {
    this.applyClientFilters();
  }

  applySearch() {
    this.applyClientFilters();
  }

  clearFilters() {
    this.searchQuery = '';
    this.selectedCuisine = 'All';
    this.isVegOnly = false;
    this.minPrice = null;
    this.maxPrice = null;
    this.selectedRestaurantId = null;
    this.applyClientFilters();
  }

  addToCart(item: MenuResponseDTO) { this.cart.addItem(item); }

  cartQty(item: MenuResponseDTO): number {
    return this.cart.cartItems().find(i => i.item.itemId === item.itemId)?.quantity ?? 0;
  }

  increment(item: MenuResponseDTO) { this.cart.addItem(item); }

  decrement(item: MenuResponseDTO) {
    const qty = this.cartQty(item);
    this.cart.updateQuantity(item.itemId, qty - 1);
  }

  get restaurants() {
    const map = new Map<number, { id: number; name: string; items: MenuResponseDTO[] }>();
    this.filteredItems().forEach(item => {
      if (!map.has(item.restaurantId)) {
        map.set(item.restaurantId, {
          id: item.restaurantId,
          name: this.restaurantService.getName(item.restaurantId),
          items: []
        });
      }
      map.get(item.restaurantId)!.items.push(item);
    });
    return Array.from(map.values());
  }
}
