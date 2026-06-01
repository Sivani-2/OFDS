import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { of } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Restaurant, RestaurantRequest } from '../models/restaurant.model';

@Injectable({ providedIn: 'root' })
export class RestaurantService {
  private http = inject(HttpClient);
  private baseUrl = `${environment.apiUrl}/api/v1/restaurants`;

  /** Shared name cache — populated once, used everywhere */
  restaurantNames = signal<Record<number, string>>({});
  private namesLoaded = false;

  /** Call once in ngOnInit of any component that needs restaurant names */
  loadNames(): void {
    if (this.namesLoaded) return;
    this.namesLoaded = true;
    this.getAllRestaurants().pipe(catchError(() => of([]))).subscribe(list => {
      const map: Record<number, string> = {};
      list.forEach(r => { map[r.restaurantId] = r.name; });
      this.restaurantNames.set(map);
    });
  }

  /** Returns real name or "Restaurant #N" as safe fallback */
  getName(id: number): string {
    return this.restaurantNames()[id] || `Restaurant #${id}`;
  }

  getAllRestaurants(): Observable<Restaurant[]> {
    return this.http.get<Restaurant[]>(`${this.baseUrl}`);
  }

  getRestaurantById(id: number): Observable<Restaurant> {
    return this.http.get<Restaurant>(`${this.baseUrl}/${id}`);
  }

  getRestaurantsByPincode(pincode: string): Observable<Restaurant[]> {
    const params = new HttpParams().set('pincode', pincode);
    return this.http.get<Restaurant[]>(`${this.baseUrl}/search`, { params });
  }

  createRestaurant(request: RestaurantRequest): Observable<Restaurant> {
    return this.http.post<Restaurant>(`${this.baseUrl}`, request);
  }

  updateRestaurant(id: number, request: RestaurantRequest): Observable<Restaurant> {
    return this.http.put<Restaurant>(`${this.baseUrl}/${id}`, request);
  }

  getMyRestaurant(ownerId: string): Observable<Restaurant> {
    return this.http.get<Restaurant>(`${this.baseUrl}/my`, { params: { ownerId } });
  }

  approveRestaurant(id: number): Observable<Restaurant> {
    return this.http.put<Restaurant>(`${this.baseUrl}/${id}/approve`, {});
  }

  getPendingRestaurants(): Observable<Restaurant[]> {
    return this.http.get<Restaurant[]>(`${this.baseUrl}/pending`);
  }

  rateRestaurant(id: number, rating: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/${id}/rate`, { rating });
  }
}
