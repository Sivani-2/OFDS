import { Component, inject, signal, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators, FormsModule } from '@angular/forms';
import { NavbarComponent } from '../../shared/components/navbar/navbar.component';
import { FoodCoverComponent } from '../../shared/components/food-cover/food-cover.component';
import { MenuService } from '../../core/services/menu.service';
import { RestaurantService } from '../../core/services/restaurant.service';
import { MenuResponseDTO } from '../../core/models/menu.model';
import { catchError, of } from 'rxjs';

@Component({
  selector: 'app-menu-management',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, FormsModule, NavbarComponent, FoodCoverComponent],
  templateUrl: './menu-management.component.html',
  styleUrl: './menu-management.component.css'
})
export class MenuManagementComponent implements OnInit {
  private fb = inject(FormBuilder);
  private menuService = inject(MenuService);
  private restaurantService = inject(RestaurantService);

  menuItems = signal<MenuResponseDTO[]>([]);
  showForm = signal(false);
  editingItem = signal<MenuResponseDTO | null>(null);
  loading = signal(false);
  pageLoading = signal(true);
  error = signal('');
  success = signal('');

  restaurantId           = signal<number>(0);
  restaurantIdInput      = '';
  showRestaurantIdPrompt = signal(false);
  restaurantPending      = signal(false);
  restaurantPincode      = '';

  private get cacheKey(): string {
    return `restaurantId_${localStorage.getItem('customerId') || 'unknown'}`;
  }

  /** Base64 data URL (or hosted URL) for the current form — uploaded by file picker */
  imageUrl = signal<string>('');
  imagePreviewName = signal<string>('');

  form = this.fb.group({
    name: ['', Validators.required],           // backend field is "name"
    description: ['', Validators.required],
    price: [0, [Validators.required, Validators.min(1)]],
    pincode: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]],
    isVeg: [true],
    cuisineType: ['Indian', Validators.required],
    available: [true]
  });

  private readonly defaultCuisines = ['Indian', 'Chinese', 'Italian', 'Mexican', 'Thai', 'Continental', 'South Indian', 'North Indian'];
  cuisineTypes: string[] = [];

  customCuisineInput = '';
  showCustomCuisine  = signal(false);

  private get customCuisinesKey(): string {
    return `customCuisines_${localStorage.getItem('restaurantId') || 'unknown'}`;
  }

  ngOnInit() {
    this.loadCustomCuisines();
    this.autoResolveRestaurantId();
  }

  private loadCustomCuisines() {
    try {
      const saved = JSON.parse(localStorage.getItem(this.customCuisinesKey) || '[]') as string[];
      const extras = saved.filter(c => !this.defaultCuisines.includes(c));
      this.cuisineTypes = [...this.defaultCuisines, ...extras];
    } catch {
      this.cuisineTypes = [...this.defaultCuisines];
    }
  }

  onCuisineChange(value: string) {
    if (value === '__custom__') {
      this.showCustomCuisine.set(true);
      this.form.get('cuisineType')?.setValue('Indian'); // reset to valid while typing
    }
  }

  addCustomCuisine() {
    const name = this.customCuisineInput.trim();
    if (!name) return;
    if (!this.cuisineTypes.includes(name)) {
      this.cuisineTypes = [...this.cuisineTypes, name];
      // Persist custom entries for this restaurant
      const extras = this.cuisineTypes.filter(c => !this.defaultCuisines.includes(c));
      localStorage.setItem(this.customCuisinesKey, JSON.stringify(extras));
    }
    this.form.get('cuisineType')?.setValue(name);
    this.customCuisineInput = '';
    this.showCustomCuisine.set(false);
  }

  cancelCustomCuisine() {
    this.customCuisineInput = '';
    this.showCustomCuisine.set(false);
  }

  private get pincodeCacheKey(): string {
    return `restaurantPincode_${localStorage.getItem('customerId') || 'unknown'}`;
  }

  private autoResolveRestaurantId() {
    const myCustomerId = (localStorage.getItem('customerId') || '').trim();

    // Restore pincode from cache immediately so Add Item works even before API returns
    const cachedPincode = localStorage.getItem(this.pincodeCacheKey) || '';
    if (cachedPincode) this.restaurantPincode = cachedPincode;

    // Always call API first — the per-owner cache cannot tell us if the restaurant is approved.
    // Cache is only used as fallback inside step 2 error handling.

    // Step 2: dedicated JWT endpoint
    this.restaurantService.getMyRestaurant(localStorage.getItem('customerId') || '').pipe(catchError(() => of(null)))
      .subscribe(r => {
        if (r?.restaurantId) {
          if (r.pincode) this.setPincode(r.pincode);
          if (!r.approved) {
            this.restaurantPending.set(true);
            this.pageLoading.set(false);
            return;
          }
          this.resolveRestaurant(r.restaurantId);
          return;
        }

        // Step 3: match from all restaurants by ownerId
        this.restaurantService.getAllRestaurants().pipe(catchError(() => of([])))
          .subscribe((list: any[]) => {
            const match = list.find(r =>
              String(r.ownerId ?? '').trim() === myCustomerId
            );
            if (match?.restaurantId) {
              if (match.pincode) this.setPincode(match.pincode);
              if (!match.approved) {
                this.restaurantPending.set(true);
                this.pageLoading.set(false);
                return;
              }
              this.resolveRestaurant(match.restaurantId);
            } else {
              this.pageLoading.set(false);
              this.showRestaurantIdPrompt.set(true);
            }
          });
      });
  }

  private setPincode(pincode: string) {
    this.restaurantPincode = pincode;
    localStorage.setItem(this.pincodeCacheKey, pincode);
  }

  resolveRestaurant(id: number) {
    localStorage.setItem(this.cacheKey, String(id));
    localStorage.setItem('restaurantId', String(id));
    this.restaurantId.set(id);
    this.pageLoading.set(false);
    // Fetch pincode if not already known from cache or step 2/3
    if (!this.restaurantPincode) {
      this.restaurantService.getRestaurantById(id)
        .pipe(catchError(() => of(null)))
        .subscribe(r => { if (r?.pincode) this.setPincode(r.pincode); });
    }
    this.loadMenu();
  }

  saveRestaurantId() {
    const id = Number(this.restaurantIdInput);
    if (!id || id <= 0) { this.error.set('Enter a valid Restaurant ID'); return; }
    this.error.set('');
    this.resolveRestaurant(id);
    this.showRestaurantIdPrompt.set(false);
  }

  loadMenu() {
    this.error.set('');
    this.menuService.getMenuByRestaurant(this.restaurantId()).subscribe({
      next: (page) => {
        const items = page.content ?? [];
        this.menuItems.set(items);
        // Extract pincode from existing items as a reliable fallback
        if (!this.restaurantPincode && items.length > 0 && items[0].pincode) {
          this.setPincode(items[0].pincode);
        }
      },
      error: (err) => {
        // 404 just means no items yet — show empty state, not an error
        if (err.status === 404) {
          this.menuItems.set([]);
        } else {
          this.error.set('Could not load menu. Make sure the Menu Service is running.');
        }
      }
    });
  }

  openAdd() {
    this.form.reset({ isVeg: true, available: true, cuisineType: 'Indian', price: 0, pincode: this.restaurantPincode });
    this.editingItem.set(null);
    this.imageUrl.set('');
    this.imagePreviewName.set('');
    this.showForm.set(true);
  }

  openEdit(item: MenuResponseDTO) {
    this.editingItem.set(item);
    this.form.patchValue({
      name: item.name,
      description: item.description,
      price: item.price,
      pincode: item.pincode,
      isVeg: item.veg ?? item.isVeg ?? false,
      cuisineType: item.cuisineType,
      available: item.available
    });
    // Pre-fill image if item already has one
    this.imageUrl.set(item.imageUrl || '');
    this.imagePreviewName.set(item.imageUrl ? 'Current image' : '');
    this.showForm.set(true);
  }

  /** Called when user picks an image file — resizes + compresses then stores as base64 */
  onFileSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    if (!file.type.startsWith('image/')) {
      this.error.set('Please select an image file (JPEG, PNG, WebP, etc.)');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      this.error.set('Image must be smaller than 5 MB');
      return;
    }

    this.error.set('');
    this.imagePreviewName.set(file.name);

    const reader = new FileReader();
    reader.onload = (e) => {
      const img = new Image();
      img.onload = () => {
        // Resize to max 400×400 keeping aspect ratio, then compress to JPEG 60%
        // This keeps base64 output well under 100KB for any food photo
        const MAX = 400;
        let { width, height } = img;
        if (width > MAX || height > MAX) {
          if (width > height) { height = Math.round(height * MAX / width); width = MAX; }
          else                { width  = Math.round(width  * MAX / height); height = MAX; }
        }
        const canvas = document.createElement('canvas');
        canvas.width  = width;
        canvas.height = height;
        canvas.getContext('2d')!.drawImage(img, 0, 0, width, height);
        const compressed = canvas.toDataURL('image/jpeg', 0.6);
        this.imageUrl.set(compressed);
      };
      img.src = e.target!.result as string;
    };
    reader.readAsDataURL(file);
  }

  clearImage() {
    this.imageUrl.set('');
    this.imagePreviewName.set('');
  }

  save() {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.loading.set(true);
    const formVal = this.form.value;
    const editing = this.editingItem();

    // Defensive: send both "isVeg" and "veg" so the backend receives it
    // regardless of whether Jackson uses getter-derived ("veg") or setter-derived ("isVeg") name.
    const vegValue = formVal.isVeg ?? false;
    const payload = {
      name: formVal.name!,
      description: formVal.description!,
      price: formVal.price!,
      restaurantId: this.restaurantId(),  // required in body by backend
      pincode: formVal.pincode!,
      isVeg: vegValue,    // backend setter setIsVeg() → property "isVeg"
      veg: vegValue,      // backend getter isVeg()   → property "veg"
      cuisineType: formVal.cuisineType!,
      available: formVal.available ?? true,
      imageUrl: this.imageUrl() || undefined   // include base64 or hosted URL if set
    };

    const call = editing
      ? this.menuService.updateMenuItem(this.restaurantId(), editing.itemId, payload)
      : this.menuService.addMenuItem(this.restaurantId(), payload);

    call.subscribe({
      next: () => {
        this.loadMenu();
        this.showForm.set(false);
        this.loading.set(false);
        this.success.set('Item saved successfully!');
        setTimeout(() => this.success.set(''), 3000);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(err.error?.message || 'Failed to save item');
      }
    });
  }

  delete(item: MenuResponseDTO) {
    if (!confirm(`Delete "${item.name}"?`)) return;
    this.menuService.deleteMenuItem(this.restaurantId(), item.itemId).subscribe({
      next: () => this.loadMenu(),
      error: () => this.error.set('Failed to delete item')
    });
  }

  toggleAvailability(item: MenuResponseDTO) {
    this.menuService.updateAvailability(item.itemId, !item.available).subscribe({
      next: () => this.loadMenu()
    });
  }

  cancel() { this.showForm.set(false); this.editingItem.set(null); }
}
