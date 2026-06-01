import { Pipe, PipeTransform } from '@angular/core';

/**
 * Consistent date formatter for the whole app.
 *
 * The Spring Boot backend emits timestamps WITHOUT a timezone suffix
 * (e.g. "2026-05-21T10:28:00").  Without a suffix the ECMAScript spec says
 * the string is parsed as *local* time — which is correct when the server is
 * running in IST and so is the browser.  We just need to format uniformly.
 *
 * Usage:
 *   {{ order.createdAt | appDate }}              → "21 May 2026, 03:58 PM"
 *   {{ order.createdAt | appDate:'dateOnly' }}   → "21 May 2026"
 *   {{ order.createdAt | appDate:'timeOnly' }}   → "03:58 PM"
 */
@Pipe({ name: 'appDate', standalone: true })
export class AppDatePipe implements PipeTransform {
  transform(value: string | null | undefined, mode: 'full' | 'dateOnly' | 'timeOnly' = 'full'): string {
    if (!value) return '—';
    // Normalise: if no timezone indicator, treat as local (do nothing — browsers already do this)
    const date = new Date(value);
    if (isNaN(date.getTime())) return value;

    const locale = 'en-IN';
    if (mode === 'dateOnly') {
      return date.toLocaleDateString(locale, { day: '2-digit', month: 'short', year: 'numeric' });
    }
    if (mode === 'timeOnly') {
      return date.toLocaleTimeString(locale, { hour: '2-digit', minute: '2-digit', hour12: true });
    }
    // full: "21 May 2026, 03:58 PM"
    const datePart = date.toLocaleDateString(locale, { day: '2-digit', month: 'short', year: 'numeric' });
    const timePart = date.toLocaleTimeString(locale, { hour: '2-digit', minute: '2-digit', hour12: true });
    return `${datePart}, ${timePart}`;
  }
}
