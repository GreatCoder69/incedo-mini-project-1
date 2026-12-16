import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom } from 'rxjs';
import { Account, errorMessage, rupees } from './core';
import { MoneyForm } from './money-form';
import { AccountStatement } from './statement';

@Component({
  imports: [RouterLink, DatePipe, MatButtonModule, MoneyForm, AccountStatement],
  template: `
    <a class="back-link" routerLink="/dashboard">← Back to overview</a>
    @if (loading()) { <div class="loading-panel" role="status">Loading account details…</div> }
    @else if (error()) { <div class="alert error" role="alert">{{ error() }} <button mat-button (click)="load()">Try again</button></div> }
    @else if (account(); as a) {
      <section class="page-heading"><div><span class="eyebrow dark">ACCOUNT DETAILS</span><h1>{{ a.type === 'SAVINGS' ? 'Savings' : 'Current' }} account<span class="heading-dot">.</span></h1><p>Your account information, all in one place.</p></div><span class="status-badge" [class.inactive]="a.status !== 'ACTIVE'">{{ a.status }}</span></section>
      <div class="detail-grid"><section class="balance-card"><div class="balance-heading"><span>AVAILABLE BALANCE</span><span aria-hidden="true">↗</span></div><div class="balance-value" data-testid="available-balance">{{ money(a.balance) }}</div><div class="balance-bottom"><span>{{ a.accountNumber }}</span><span class="currency-tag">{{ a.currency }}</span></div></section>
      <section class="details-panel"><h2>Account information</h2><dl><div><dt>Account number</dt><dd>{{ a.accountNumber }}</dd></div><div><dt>Account type</dt><dd>{{ a.type === 'SAVINGS' ? 'Savings' : 'Current' }}</dd></div><div><dt>Currency</dt><dd>Indian rupee (INR)</dd></div><div><dt>Opened on</dt><dd>{{ a.openedAt | date:'d MMM y':'+0530' }}</dd></div><div><dt>Overdraft</dt><dd>Not permitted</dd></div></dl></section></div>
      @if (balanceError()) { <p class="alert error phase-notice" role="alert">{{ balanceError() }} <button mat-button (click)="refreshBalance()">Refresh balance</button></p> }
      <app-money-form [account]="a" (completed)="refreshBalance()" />
      <app-account-statement [accountId]="a.id" [revision]="statementRevision()" />
    }
  `
})
export class AccountDetailComponent {
  private http = inject(HttpClient); private route = inject(ActivatedRoute);
  account = signal<Account | null>(null); loading = signal(true); error = signal(''); money = rupees;
  balanceError = signal('');
  statementRevision = signal(0);
  constructor() { void this.load(); }
  async load(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try { this.account.set(await this.fetchAccount()); }
    catch (error) { this.error.set(errorMessage(error)); }
    finally { this.loading.set(false); }
  }
  async refreshBalance(): Promise<void> {
    this.statementRevision.update(value => value + 1);
    this.balanceError.set('');
    try { this.account.set(await this.fetchAccount()); }
    catch { this.balanceError.set('The transaction has posted, but the displayed balance could not be refreshed.'); }
  }
  private fetchAccount(): Promise<Account> {
    return firstValueFrom(this.http.get<Account>(`/api/v1/accounts/${this.route.snapshot.paramMap.get('id')}`));
  }
}
