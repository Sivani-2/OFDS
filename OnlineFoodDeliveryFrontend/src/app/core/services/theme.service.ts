import { Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class ThemeService {
  private _dark = signal(false);
  isDark = this._dark.asReadonly();

  constructor() {
    // Restore persisted theme on startup
    const saved = localStorage.getItem('theme') || 'light';
    this._dark.set(saved === 'dark');
    document.documentElement.setAttribute('data-theme', saved);
  }

  toggle() {
    const next = !this._dark();
    this._dark.set(next);
    const theme = next ? 'dark' : 'light';
    localStorage.setItem('theme', theme);
    document.documentElement.setAttribute('data-theme', theme);
  }
}
