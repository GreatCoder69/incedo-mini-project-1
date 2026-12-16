import { DatePipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, inject, input, OnChanges, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom } from 'rxjs';
import { errorMessage, rupees } from './core';

interface StatementEntry {
  reference: string;
  postedAt: string;
  type: 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER' | 'INTEREST';
  direction: 'DEBIT' | 'CREDIT';
  amount: string;
  runningBalance: string;
}

interface StatementPage {
  snapshot: string;
  openingBalance: string;
  closingBalance: string;
  totalEntries: number;
  page: number;
  size: number;
  entries: StatementEntry[];
}

@Component({
  selector: 'app-account-statement',
  imports: [ReactiveFormsModule, MatButtonModule, DatePipe],
  template: `
    <section class="details-panel statement-panel" aria-labelledby="statement-heading">
      <div class="panel-heading"><div><h2 id="statement-heading">Account statement</h2><p class="muted">Dates are inclusive and shown in IST.</p></div><button mat-button type="button" (click)="apply()" [disabled]="busy()">Refresh statement</button></div>
      <form [formGroup]="filter" (ngSubmit)="apply()">
        <div class="filter-fields">
          <div class="form-field"><label for="statement-from">From date</label><input id="statement-from" type="date" formControlName="from"></div>
          <div class="form-field"><label for="statement-to">To date</label><input id="statement-to" type="date" formControlName="to"></div>
          <div class="form-field"><label for="statement-type">Filter by transaction type</label><select id="statement-type" formControlName="type">
            <option value="">All transactions</option><option value="DEPOSIT">Deposits</option><option value="WITHDRAWAL">Withdrawals</option><option value="TRANSFER">Transfers</option><option value="INTEREST">Interest</option>
          </select></div>
        </div>
        <div class="panel-actions"><button mat-flat-button type="submit" [disabled]="busy()">Apply filters</button><button mat-button type="button" (click)="clear()" [disabled]="busy()">Clear filters</button></div>
      </form>
      @if (error()) { <p class="alert error statement-feedback" role="alert">{{ error() }}</p> }
      @if (busy()) { <p class="muted statement-feedback" role="status">Loading statement…</p> }
      @if (result(); as r) {
        <dl class="statement-balances"><div><dt>Opening balance</dt><dd data-testid="statement-opening">{{ money(r.openingBalance) }}</dd></div><div><dt>Closing balance</dt><dd data-testid="statement-closing">{{ money(r.closingBalance) }}</dd></div></dl>
        @if (r.entries.length) {
          <div class="table-scroll" tabindex="0" role="region" aria-label="Statement transactions, scroll for all columns">
            <table class="data-table statement-table" aria-label="Statement transactions"><thead><tr><th scope="col">Posted (IST)</th><th scope="col">Transaction</th><th scope="col" class="number">Debit</th><th scope="col" class="number">Credit</th><th scope="col" class="number">Running balance</th></tr></thead>
              <tbody>@for (entry of r.entries; track entry.reference) {
                <tr><td>{{ entry.postedAt | date:'d MMM y, h:mm a':'+0530' }}</td><td><span>{{ description(entry) }}</span><small class="row-reference">{{ entry.reference }}</small></td>
                  <td class="number">{{ entry.direction === 'DEBIT' ? money(entry.amount) : '—' }}</td><td class="number">{{ entry.direction === 'CREDIT' ? money(entry.amount) : '—' }}</td><td class="number running-balance">{{ money(entry.runningBalance) }}</td></tr>
              }</tbody>
            </table>
          </div>
          <div class="pagination"><span>{{ r.page * r.size + 1 }}–{{ last(r) }} of {{ r.totalEntries }} entries</span><div class="panel-actions">
            <button mat-button type="button" (click)="load(r.page - 1)" [disabled]="busy() || r.page === 0">Previous statement page</button>
            <button mat-button type="button" (click)="load(r.page + 1)" [disabled]="busy() || last(r) >= r.totalEntries">Next statement page</button>
          </div></div>
        } @else { <p class="muted statement-feedback" role="status">No transactions match these filters.</p> }
      }
    </section>
  `
})
export class AccountStatement implements OnChanges {
  private http = inject(HttpClient);
  private fb = inject(FormBuilder);
  accountId = input.required<string>();
  revision = input(0);
  busy = signal(false);
  error = signal('');
  result = signal<StatementPage | null>(null);
  filter = this.fb.nonNullable.group({ from: '', to: '', type: '' });
  private applied = this.filter.getRawValue();
  private latestRequest = 0;
  money = rupees;

  ngOnChanges(): void { void this.load(0, false); }

  apply(): void {
    const value = this.filter.getRawValue();
    if (value.from && value.to && value.from > value.to) {
      this.error.set('From date must be on or before To date.');
      return;
    }
    this.applied = value;
    void this.load(0, false);
  }

  clear(): void { this.filter.reset(); this.apply(); }

  async load(page: number, preserveSnapshot = true): Promise<void> {
    const request = ++this.latestRequest;
    const snapshot = this.result()?.snapshot;
    this.error.set('');
    this.busy.set(true);
    if (!preserveSnapshot) this.result.set(null);
    let params = new HttpParams().set('page', page).set('size', 10);
    for (const [key, value] of Object.entries(this.applied)) if (value) params = params.set(key, value);
    // Paging backwards to the first page keeps the same ledger snapshot too.
    if (snapshot && preserveSnapshot) params = params.set('snapshot', snapshot);
    try {
      const next = await firstValueFrom(this.http.get<StatementPage>(`/api/v1/accounts/${this.accountId()}/statement`, { params }));
      if (request === this.latestRequest) this.result.set(next);
    } catch (error) {
      if (request === this.latestRequest) this.error.set(errorMessage(error));
    } finally {
      if (request === this.latestRequest) this.busy.set(false);
    }
  }

  last(page: StatementPage): number { return Math.min((page.page + 1) * page.size, page.totalEntries); }

  description(entry: StatementEntry): string {
    if (entry.type === 'TRANSFER') return entry.direction === 'CREDIT' ? 'Transfer in' : 'Transfer out';
    return { DEPOSIT: 'Deposit', WITHDRAWAL: 'Withdrawal', INTEREST: 'Interest' }[entry.type];
  }
}
