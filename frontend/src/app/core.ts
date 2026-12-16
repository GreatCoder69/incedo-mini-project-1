import { inject, Injectable, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Router } from '@angular/router';
import { catchError, firstValueFrom, throwError } from 'rxjs';

export interface BankUser { id: string; email: string; displayName: string; role: 'CUSTOMER' | 'ADMIN'; }
export interface Account { id: string; accountNumber: string; type: 'SAVINGS' | 'CURRENT'; status: 'ACTIVE' | 'FROZEN' | 'CLOSED'; currency: string; balance: string; openedAt: string; }
export interface AdminSummary { customers: number; accounts: number; activeAccounts: number; }

@Injectable({ providedIn: 'root' })
export class Session {
  private http = inject(HttpClient);
  user = signal<BankUser | null>(null);
  csrf = signal<{ token: string; headerName: string } | null>(null);
  async refreshCsrf(): Promise<void> {
    this.csrf.set(await firstValueFrom(this.http.get<{ token: string; headerName: string }>('/api/v1/auth/csrf')));
  }
  async restore(): Promise<BankUser | null> {
    if (this.user()) return this.user();
    try {
      const user = await firstValueFrom(this.http.get<BankUser>('/api/v1/auth/me'));
      this.user.set(user);
      return user;
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 401) return null;
      throw error;
    }
  }
  async login(email: string, password: string): Promise<BankUser> {
    await this.refreshCsrf();
    const body = new URLSearchParams({ email: email.trim().toLowerCase(), password });
    await firstValueFrom(this.http.post('/api/v1/auth/login', body.toString(), {
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, responseType: 'text'
    }));
    this.user.set(null);
    const user = await this.restore();
    if (!user) throw new Error('Please sign in again.');
    await this.refreshCsrf();
    return user;
  }
  async logout(): Promise<void> {
    await this.refreshCsrf();
    await firstValueFrom(this.http.post('/api/v1/auth/logout', {}, { responseType: 'text' }));
    this.user.set(null); this.csrf.set(null);
  }
}

export const sessionInterceptor: HttpInterceptorFn = (req, next) => {
  const session = inject(Session);
  const router = inject(Router);
  const token = session.csrf();
  if (token && req.url.startsWith('/api/') && !['GET', 'HEAD', 'OPTIONS'].includes(req.method)) {
    req = req.clone({ setHeaders: { [token.headerName]: token.token } });
  }
  return next(req).pipe(catchError((error: HttpErrorResponse) => {
    if (error.status === 401 && !req.url.includes('/auth/')) {
      session.user.set(null);
      void router.navigate(['/login'], { queryParams: { expired: '1' } });
    }
    return throwError(() => error);
  }));
};

export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0 || error.status === 502 || error.status === 503) return 'The service is unavailable or waking up. Please wait a moment and try again.';
    if (error.status === 429) return 'Too many sign-in attempts. Please wait one minute and try again.';
    if (typeof error.error === 'string') {
      try { return (JSON.parse(error.error) as { detail: string }).detail || 'Unable to complete the request.'; } catch { /* generic message below */ }
    }
    if (error.error?.detail) return error.error.detail as string;
  }
  return 'Unable to complete the request. Please try again.';
}

// Format decimal strings without using binary floating point for financial arithmetic.
export function rupees(amount: string): string {
  const [whole, fraction = '00'] = amount.split('.');
  const last = whole.slice(-3);
  const prefix = whole.slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',');
  return `₹${prefix ? prefix + ',' : ''}${last}.${fraction.padEnd(2, '0')}`;
}
export function totalBalance(accounts: Account[]): string {
  const paise = accounts.reduce((sum, account) => {
    const [whole, fraction = '00'] = account.balance.split('.');
    return sum + BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'));
  }, 0n);
  return `${paise / 100n}.${String(paise % 100n).padStart(2, '0')}`;
}
