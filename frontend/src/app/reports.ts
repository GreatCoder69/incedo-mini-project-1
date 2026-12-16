import { DatePipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom } from 'rxjs';
import { Session, errorMessage, rupees } from './core';

type Outcome = 'CREDITED' | 'DEFERRED' | 'CLOSED' | 'NOT_ELIGIBLE' | 'ZERO';
interface InterestRow {
  accountNumber: string; displayName: string; basis: string | null; annualRatePercent: string;
  creditedAmount: string; outcome: Outcome; reference: string | null; processedAt: string;
}
interface InterestRun {
  id: string; status: string; startedAt: string; finishedAt: string | null;
  creditedCount: number; failedCount: number; administrator: string | null;
}
interface MonthlyReport {
  period: string; latestCompletedMonth: string; annualRatePercent: string | null;
  totals: { accountCount: number; creditedCount: number; deferredCount: number; totalCredited: string };
  results: { items: InterestRow[]; page: number; hasNext: boolean };
  runs: InterestRun[];
}
interface VolumeReport {
  from: string; to: string; limit: number;
  items: { rank: number; accountNumber: string; type: string; displayName: string; transactionCount: number; throughput: string }[];
}

@Component({
  imports: [DatePipe, MatButtonModule, ReactiveFormsModule],
  template: `
    <section class="page-heading"><div><h1>Reports<span class="heading-dot">.</span></h1><p>Review monthly savings interest and transaction activity.</p></div></section>
    <div class="panel-actions report-tabs" aria-label="Report view">
      <button mat-button type="button" (click)="view.set('interest')" [attr.aria-pressed]="view() === 'interest'">Monthly interest</button>
      <button mat-button type="button" (click)="showVolume()" [attr.aria-pressed]="view() === 'volume'">Top accounts</button>
    </div>

    @if (view() === 'interest') {
      <section class="details-panel" aria-labelledby="interest-title">
        <h2 id="interest-title">Monthly savings interest</h2>
        <p class="muted">Interest uses the closing balance for the selected month and the annual rate divided by 12. Only completed months in IST can be processed.</p>
        <form class="report-filter" (submit)="$event.preventDefault(); selectMonth()">
          <div class="form-field"><label for="interest-month">Interest month</label><input id="interest-month" type="month" [formControl]="month" [attr.max]="interest()?.latestCompletedMonth || null" required></div>
          <button mat-flat-button type="submit" [disabled]="interestBusy() || runBusy()">Show month</button>
        </form>
        @if (interestError()) { <p class="alert error" role="alert">{{ interestError() }}</p> }
        @if (runNotice()) { <p class="alert info" role="status">{{ runNotice() }}</p> }
        @if (interestBusy()) { <p role="status">Loading interest report…</p> }
        @if (interest(); as r) {
          <div class="panel-heading"><div><h3>Results for {{ r.period }}</h3><p class="muted">{{ r.annualRatePercent === null ? 'Rate is recorded on the first run.' : 'Annual rate ' + r.annualRatePercent + '%' }}</p></div>
            <button mat-stroked-button type="button" [disabled]="runBusy() || interestBusy()" (click)="confirmRun.set(r.period)">Run interest for {{ r.period }}</button>
          </div>
          @if (confirmRun() === r.period) {
            <div class="alert info"><p>Process all pending savings accounts for {{ r.period }}? Already credited accounts are skipped.</p><div class="panel-actions">
              <button mat-flat-button type="button" [disabled]="runBusy()" (click)="run(r.period)">{{ runBusy() ? 'Processing…' : 'Confirm interest run' }}</button>
              <button mat-button type="button" [disabled]="runBusy()" (click)="confirmRun.set(null)">Cancel</button>
            </div></div>
          }
          <dl class="statement-balances"><div><dt>Total credited</dt><dd>{{ money(r.totals.totalCredited) }}</dd></div><div><dt>Accounts credited</dt><dd>{{ r.totals.creditedCount }} of {{ r.totals.accountCount }}</dd></div><div><dt>Deferred</dt><dd>{{ r.totals.deferredCount }}</dd></div></dl>
          @if (r.results.items.length) {
            <div class="table-scroll" role="region" tabindex="0" aria-label="Monthly interest results, scroll for all columns">
              <table class="data-table report-table" aria-label="Monthly interest results"><thead><tr><th scope="col">Account</th><th scope="col">Customer</th><th scope="col" class="number">Closing balance basis</th><th scope="col" class="number">Rate (annual)</th><th scope="col" class="number">Credited</th><th scope="col">Outcome</th></tr></thead><tbody>
                @for (row of r.results.items; track row.accountNumber) {
                  <tr><td>{{ row.accountNumber }}</td><td>{{ row.displayName }}</td><td class="number">{{ row.basis === null ? '—' : money(row.basis) }}</td><td class="number">{{ row.annualRatePercent }}%</td><td class="number">{{ money(row.creditedAmount) }}</td><td>{{ outcome(row.outcome) }} @if (row.reference) { <small class="row-reference">{{ row.reference }}</small> }</td></tr>
                }
              </tbody></table>
            </div>
            <div class="pagination"><span>Page {{ r.results.page + 1 }}</span><div class="panel-actions"><button mat-button type="button" (click)="loadInterest(r.period, r.results.page - 1)" [disabled]="!r.results.page || interestBusy() || runBusy()">Previous interest page</button><button mat-button type="button" (click)="loadInterest(r.period, r.results.page + 1)" [disabled]="!r.results.hasNext || interestBusy() || runBusy()">Next interest page</button></div></div>
          } @else if (!interestBusy()) { <p class="statement-feedback">No savings results for this month.</p> }
          <details class="interest-run-history" open>
            <summary>Recent runs</summary>
            @if (r.runs.length) {
              <div class="table-scroll" role="region" tabindex="0" aria-label="Recent interest runs">
                <table class="data-table report-table" aria-label="Recent interest runs"><thead><tr><th scope="col">Started (IST)</th><th scope="col">Requested by</th><th scope="col">Status</th><th scope="col" class="number">New credits</th><th scope="col" class="number">Errors</th></tr></thead><tbody>
                  @for (run of r.runs; track run.id) { <tr><td>{{ run.startedAt | date:'d MMM y, h:mm:ss a':'+0530' }}</td><td>{{ run.administrator || 'Automatic' }}</td><td>{{ run.status }}</td><td class="number">{{ run.creditedCount }}</td><td class="number">{{ run.failedCount }}</td></tr> }
                </tbody></table>
              </div>
            } @else { <p class="muted">No runs recorded for this month.</p> }
          </details>
        }
      </section>
    } @else {
      <section class="details-panel" aria-labelledby="volume-title">
        <h2 id="volume-title">Top accounts by transaction volume</h2>
        <p class="muted">Ranked by number of deposits, withdrawals, and transfers. A transfer counts once for each affected account. Throughput is the sum of money in and out. Dates are inclusive in IST.</p>
        <form [formGroup]="dates" (ngSubmit)="selectVolume()">
          <div class="filter-fields"><div class="form-field"><label for="volume-from">From date</label><input id="volume-from" type="date" formControlName="from"></div>
            <div class="form-field"><label for="volume-to">To date</label><input id="volume-to" type="date" formControlName="to"></div>
            <div class="form-field"><label for="volume-limit">Top N</label><input id="volume-limit" type="number" min="1" max="50" step="1" formControlName="limit"></div></div>
          <button mat-flat-button type="submit" [disabled]="volumeBusy()">Apply report filters</button>
        </form>
        @if (volumeError()) { <p role="alert" class="alert error statement-feedback">{{ volumeError() }}</p> }
        @if (volumeBusy()) { <p role="status" class="statement-feedback">Loading transaction volume…</p> }
        @if (volume(); as v) {
          <p class="muted statement-feedback">{{ v.from }} through {{ v.to }}</p>
          @if (v.items.length) {
            <div class="table-scroll" role="region" tabindex="0" aria-label="Top accounts, scroll for all columns">
              <table class="data-table report-table" aria-label="Top accounts by transaction volume"><thead><tr><th scope="col">Rank</th><th scope="col">Account</th><th scope="col">Customer</th><th scope="col" class="number">Transactions</th><th scope="col" class="number">Throughput</th></tr></thead><tbody>
                @for (item of v.items; track item.accountNumber) { <tr><td>{{ item.rank }}</td><td>{{ item.accountNumber }}<small class="row-reference">{{ item.type === 'SAVINGS' ? 'Savings' : 'Current' }}</small></td><td>{{ item.displayName }}</td><td class="number">{{ item.transactionCount }}</td><td class="number">{{ money(item.throughput) }}</td></tr> }
              </tbody></table>
            </div>
          } @else { <p>No transactions match this date range.</p> }
        }
      </section>
    }
  `
})
export class ReportsComponent {
  private http = inject(HttpClient);
  private session = inject(Session);
  private fb = inject(FormBuilder);
  view = signal<'interest' | 'volume'>('interest');
  interest = signal<MonthlyReport | null>(null);
  volume = signal<VolumeReport | null>(null);
  interestBusy = signal(false);
  volumeBusy = signal(false);
  runBusy = signal(false);
  interestError = signal('');
  volumeError = signal('');
  runNotice = signal('');
  confirmRun = signal<string | null>(null);
  month = this.fb.nonNullable.control('');
  dates = this.fb.nonNullable.group({ from: '', to: '', limit: [10, [Validators.min(1), Validators.max(50)]] });
  money = rupees;

  constructor() { void this.loadInterest(); }

  selectMonth(): void {
    this.confirmRun.set(null); this.runNotice.set('');
    if (!/^\d{4}-\d{2}$/.test(this.month.value)) { this.interestError.set('Choose a month.'); return; }
    void this.loadInterest(this.month.value);
  }

  async loadInterest(month?: string, page = 0): Promise<void> {
    if (this.interestBusy()) return;
    this.interestBusy.set(true); this.interestError.set('');
    let params = new HttpParams().set('page', page);
    if (month) params = params.set('month', month);
    try {
      const result = await firstValueFrom(this.http.get<MonthlyReport>('/api/v1/admin/reports/interest', { params }));
      this.interest.set(result); this.month.setValue(result.period);
    } catch (error) { this.interestError.set(errorMessage(error)); }
    finally { this.interestBusy.set(false); }
  }

  async run(month: string): Promise<void> {
    if (this.runBusy()) return;
    this.runBusy.set(true); this.interestError.set(''); this.runNotice.set('');
    try {
      await this.session.refreshCsrf();
      const result = await firstValueFrom(this.http.post<InterestRun>('/api/v1/admin/interest/runs', { month }));
      this.confirmRun.set(null);
      this.runNotice.set(`${result.creditedCount} new ${result.creditedCount === 1 ? 'credit' : 'credits'}. ${result.failedCount} ${result.failedCount === 1 ? 'error' : 'errors'}.`);
      await this.loadInterest(month);
    } catch (error) { this.interestError.set(errorMessage(error)); }
    finally { this.runBusy.set(false); }
  }

  showVolume(): void {
    this.view.set('volume');
    if (!this.volume()) void this.loadVolume();
  }

  selectVolume(): void {
    const { from, to, limit } = this.dates.getRawValue();
    if ((from && to && from > to) || !Number.isInteger(limit) || limit < 1 || limit > 50) {
      this.volumeError.set('Enter an ordered date range and a whole number from 1 to 50.');
      return;
    }
    void this.loadVolume(from, to, limit);
  }

  private async loadVolume(from = '', to = '', limit = 10): Promise<void> {
    if (this.volumeBusy()) return;
    this.volumeBusy.set(true); this.volumeError.set('');
    let params = new HttpParams().set('limit', limit);
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    try {
      const result = await firstValueFrom(this.http.get<VolumeReport>('/api/v1/admin/reports/top-accounts', { params }));
      this.volume.set(result); this.dates.setValue({ from: result.from, to: result.to, limit: result.limit });
    } catch (error) { this.volumeError.set(errorMessage(error)); }
    finally { this.volumeBusy.set(false); }
  }

  outcome(value: Outcome): string {
    return { CREDITED: 'Credited', DEFERRED: 'Deferred (frozen)', CLOSED: 'Skipped (closed)',
      NOT_ELIGIBLE: 'Skipped (opened this month)', ZERO: 'No credit due' }[value];
  }
}
