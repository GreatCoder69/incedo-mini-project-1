import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom } from 'rxjs';
import { Account, Session, errorMessage, rupees, totalBalance } from './core';

@Component({
  imports: [RouterLink, MatButtonModule],
  template: `
    <section class="page-heading"><div><span class="eyebrow dark">YOUR FINANCIAL PICTURE</span><h1>Hello, {{ firstName() }}<span class="heading-dot">.</span></h1><p>Everything starts with a clear overview.</p></div><span class="date-label">{{ today }}</span></section>
    @if (loading()) { <div class="loading-panel" role="status">Loading your accounts…</div> }
    @else if (error()) { <div class="alert error" role="alert">{{ error() }} <button mat-button (click)="load()">Try again</button></div> }
    @else {
      <div class="summary-grid">
        <section class="balance-card"><div class="balance-heading"><span>TOTAL ACCOUNT BALANCE</span><span class="balance-symbol" aria-hidden="true">↗</span></div><div class="balance-value" data-testid="total-balance">{{ money(total(accounts())) }}</div><div class="balance-bottom"><span>Across {{ accounts().length }} accounts</span><span class="currency-tag">INR</span></div></section>
        <section class="metric-card"><span class="metric-icon" aria-hidden="true">▤</span><span class="metric-label">Your accounts</span><strong>{{ accounts().length.toString().padStart(2, '0') }}</strong><span class="muted">One place. A complete view.</span></section>
        <section class="metric-card"><span class="metric-icon accent" aria-hidden="true">✓</span><span class="metric-label">Active accounts</span><strong>{{ active().toString().padStart(2, '0') }}</strong><span class="muted">Account status checked live</span></section>
      </div>
      <div class="section-heading"><h2>Your accounts</h2><button mat-flat-button type="button" (click)="opening.set(!opening())" [attr.aria-expanded]="opening()" [disabled]="saving()">Open account</button></div>
      @if (opening()) {
        <form class="details-panel opening-panel" (submit)="$event.preventDefault(); openAccount(type.value)">
          <h3>Open an account</h3>
          <div class="form-field"><label for="new-account-type">Account type</label>
            <select #type id="new-account-type" [disabled]="saving()"><option value="SAVINGS">Savings</option><option value="CURRENT">Current</option></select>
          </div>
          @if (openError()) { <p class="alert error" role="alert">{{ openError() }}</p> }
          <button mat-flat-button type="submit" [disabled]="saving()">{{ saving() ? 'Opening…' : 'Confirm account opening' }}</button>
        </form>
      }
      @if (opened()) { <p class="alert info" role="status">{{ opened() }}</p> }
      <div class="account-grid">
        @for (account of accounts(); track account.id) {
          <a class="account-card" [routerLink]="['/accounts', account.id]" [attr.aria-label]="account.type + ' account ending ' + account.accountNumber.slice(-4)">
            <div class="account-card-top"><span class="account-icon" aria-hidden="true">{{ account.type === 'SAVINGS' ? '◈' : '▥' }}</span><span class="status-badge" [class.inactive]="account.status !== 'ACTIVE'">{{ account.status }}</span></div>
            <h3>{{ account.type === 'SAVINGS' ? 'Savings account' : 'Current account' }}</h3><p class="account-number">•••• •••• {{ account.accountNumber.slice(-4) }}</p>
            <div class="account-card-bottom"><div><span>Available balance</span><strong>{{ money(account.balance) }}</strong></div><span class="circle-arrow" aria-hidden="true">↗</span></div>
          </a>
        } @empty { <div class="empty-state"><p>No accounts yet. Open a savings or current account to get started.</p></div> }
      </div>
      @if (accounts().length) { <p class="muted account-hint">Choose an account card to deposit, withdraw, or transfer demo funds.</p> }
    }
  `
})
export class DashboardComponent {
  private http = inject(HttpClient); private session = inject(Session);
  accounts = signal<Account[]>([]); loading = signal(true); error = signal('');
  opening = signal(false); saving = signal(false); openError = signal(''); opened = signal('');
  money = rupees; total = totalBalance;
  today = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Asia/Kolkata' }).format(new Date());
  firstName = () => this.session.user()?.displayName.split(' ')[0] ?? 'there';
  active = () => this.accounts().filter(a => a.status === 'ACTIVE').length;
  constructor() { void this.load(); }
  async load(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try { this.accounts.set(await firstValueFrom(this.http.get<Account[]>('/api/v1/accounts'))); }
    catch (error) { this.error.set(errorMessage(error)); }
    finally { this.loading.set(false); }
  }
  async openAccount(type: string): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true); this.openError.set(''); this.opened.set('');
    try {
      await this.session.refreshCsrf();
      const account = await firstValueFrom(this.http.post<Account>('/api/v1/accounts', { type }));
      this.accounts.update(accounts => [...accounts, account]);
      this.opening.set(false);
      this.opened.set(`Account ending ${account.accountNumber.slice(-4)} is open.`);
    } catch (error) { this.openError.set(errorMessage(error)); }
    finally { this.saving.set(false); }
  }
}
