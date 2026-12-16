import { Component, inject, signal } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom } from 'rxjs';
import { Account, AdminSummary, Session, errorMessage, rupees } from './core';

interface Customer { id: string; displayName: string; email: string; createdAt: string; accountCount: number; }
interface ManagedAccount extends Account { customerId: string; displayName: string; email: string; }
type Action = 'FREEZE' | 'UNFREEZE' | 'CLOSE';
interface AuditEvent {
  action: Action; previousStatus: Account['status']; newStatus: Account['status']; reason: string;
  actorEmail: string; changedAt: string;
}
interface Detail { account: ManagedAccount; audit: AuditEvent[]; }
interface Slice<T> { items: T[]; page: number; hasNext: boolean; }

@Component({
  imports: [MatButtonModule, ReactiveFormsModule, DatePipe],
  template: `
    <section class="page-heading"><div><span class="eyebrow dark">BANK OPERATIONS</span><h1>Administration<span class="heading-dot">.</span></h1><p>A clear view of your banking workspace.</p></div><span class="count-pill">Administrator access</span></section>
    @if (summaryError()) { <div class="alert error" role="alert">{{ summaryError() }} <button mat-button (click)="loadSummary()">Retry summary</button></div> }
    @if (summary(); as s) {
      <div class="admin-metrics"><section class="metric-card"><span class="metric-label">Customers</span><strong>{{ s.customers }}</strong></section><section class="metric-card"><span class="metric-label">Accounts</span><strong>{{ s.accounts }}</strong></section><section class="metric-card"><span class="metric-label">Active accounts</span><strong>{{ s.activeAccounts }}</strong></section></div>
    }
    <section class="details-panel admin-scope">
      @if (selectedId()) {
        <div class="panel-heading"><button mat-button type="button" (click)="leaveDetail()" [disabled]="saving()">← Back to directory</button><button mat-button type="button" (click)="openDetail(selectedId()!)" [disabled]="saving() || detailBusy()">Refresh account</button></div>
        @if (detailBusy()) { <p role="status">Loading account details…</p> }
        @if (detailError()) { <p class="alert error" role="alert">{{ detailError() }}</p> }
        @if (notice()) { <p class="alert info" role="status">{{ notice() }}</p> }
        @if (detail(); as d) {
          <div class="panel-heading"><h2>Account {{ d.account.accountNumber }}</h2><span class="status-badge" [class.inactive]="d.account.status !== 'ACTIVE'">{{ d.account.status }}</span></div>
          <dl class="admin-account-facts"><div><dt>Customer</dt><dd>{{ d.account.displayName }}</dd></div><div><dt>Email</dt><dd>{{ d.account.email }}</dd></div><div><dt>Account type</dt><dd>{{ d.account.type === 'SAVINGS' ? 'Savings' : 'Current' }}</dd></div><div><dt>Available balance</dt><dd>{{ money(d.account.balance) }}</dd></div><div><dt>Opened (IST)</dt><dd>{{ d.account.openedAt | date:'d MMM y':'+0530' }}</dd></div></dl>
          @if (action(); as a) {
            <form class="opening-panel account-action" (submit)="$event.preventDefault(); changeStatus(a)">
              <h3>{{ actionLabel(a) }}</h3>
              @if (a === 'CLOSE') { <p>Closing is permanent. The account and its statement remain on record.</p> }
              <div class="form-field"><label for="status-reason">Reason (required)</label><textarea id="status-reason" [formControl]="reason" maxlength="240" rows="3"></textarea></div>
              <div class="panel-actions"><button mat-flat-button type="submit" [disabled]="saving() || !reason.value.trim()">{{ saving() ? 'Saving…' : 'Confirm ' + actionLabel(a).toLowerCase() }}</button><button mat-button type="button" (click)="action.set(null)" [disabled]="saving()">Cancel</button></div>
            </form>
          } @else {
            <div class="panel-actions account-action">
              @if (d.account.status === 'ACTIVE') {
                <button mat-stroked-button type="button" (click)="begin('FREEZE')">Freeze</button>
                <button mat-stroked-button type="button" (click)="begin('CLOSE')" [disabled]="!isZero(d.account.balance)">Close account</button>
                @if (!isZero(d.account.balance)) { <span class="muted">A zero balance is required for closure.</span> }
              } @else if (d.account.status === 'FROZEN') { <button mat-stroked-button type="button" (click)="begin('UNFREEZE')">Unfreeze</button> }
              @else { <p class="muted">This account is permanently closed.</p> }
            </div>
          }
          <h3>Status history</h3>
          @if (d.audit.length) {
            <ul class="status-history">@for (event of d.audit; track $index) {
              <li><strong>{{ event.previousStatus }} → {{ event.newStatus }}</strong><span>{{ event.changedAt | date:'d MMM y, h:mm a':'+0530' }} IST · {{ event.actorEmail }}</span><p>{{ event.reason }}</p></li>
            }</ul>
          } @else { <p class="muted">No status changes recorded.</p> }
        }
      } @else {
        <div class="panel-heading"><h2>Directory</h2><div class="panel-actions" aria-label="Directory view">
          <button mat-button type="button" (click)="show('customers')" [attr.aria-pressed]="directory() === 'customers'">Customers</button>
          <button mat-button type="button" (click)="show('accounts')" [attr.aria-pressed]="directory() === 'accounts'">Accounts</button>
        </div></div>
        @if (customer(); as c) { <p>Accounts for <strong>{{ c.displayName }}</strong> <button mat-button type="button" (click)="show('accounts')">Clear customer</button></p> }
        <form [formGroup]="filters" (ngSubmit)="search()">
          <div class="filter-fields"><div class="form-field"><label for="admin-search">{{ directory() === 'customers' ? 'Name or email' : 'Account number, customer name or email' }}</label><input id="admin-search" formControlName="q" type="search" maxlength="120"></div>
            @if (directory() === 'accounts') { <div class="form-field"><label for="status-filter">Account status</label><select id="status-filter" formControlName="status"><option value="">Any status</option><option value="ACTIVE">Active</option><option value="FROZEN">Frozen</option><option value="CLOSED">Closed</option></select></div> }
          </div>
          <div class="panel-actions"><button mat-flat-button type="submit" [disabled]="directoryBusy()">Search</button><button mat-button type="button" (click)="clearSearch()" [disabled]="directoryBusy()">Clear search</button></div>
        </form>
        @if (directoryError()) { <p class="alert error statement-feedback" role="alert">{{ directoryError() }}</p> }
        @if (directoryBusy()) { <p role="status" class="statement-feedback">Loading directory…</p> }
        @else if (directory() === 'customers') {
          @if (customers().length) {
            <div class="table-scroll" tabindex="0" role="region" aria-label="Customer directory">
              <table class="data-table" aria-label="Customers"><thead><tr><th scope="col">Name</th><th scope="col">Email</th><th scope="col">Accounts</th><th scope="col">Action</th></tr></thead><tbody>
                @for (c of customers(); track c.id) { <tr><td>{{ c.displayName }}</td><td>{{ c.email }}</td><td>{{ c.accountCount }}</td><td><button mat-button type="button" (click)="show('accounts', c)">View accounts</button></td></tr> }
              </tbody></table>
            </div>
          } @else if (!directoryError()) { <p class="statement-feedback">No customers match this search.</p> }
        } @else {
          @if (accounts().length) {
            <div class="table-scroll" tabindex="0" role="region" aria-label="Account directory">
              <table class="data-table" aria-label="Accounts"><thead><tr><th scope="col">Account</th><th scope="col">Customer</th><th scope="col">Type</th><th scope="col">Status</th><th scope="col" class="number">Balance</th><th scope="col">Action</th></tr></thead><tbody>
                @for (a of accounts(); track a.id) { <tr><td>{{ a.accountNumber }}</td><td>{{ a.displayName }}</td><td>{{ a.type === 'SAVINGS' ? 'Savings' : 'Current' }}</td><td><span class="status-badge" [class.inactive]="a.status !== 'ACTIVE'">{{ a.status }}</span></td><td class="number">{{ money(a.balance) }}</td><td><button mat-button type="button" (click)="openDetail(a.id)">Manage</button></td></tr> }
              </tbody></table>
            </div>
          } @else if (!directoryError()) { <p class="statement-feedback">No accounts match this search.</p> }
        }
        <div class="pagination"><span>Page {{ page() + 1 }}</span><div class="panel-actions"><button mat-button type="button" (click)="loadDirectory(page() - 1)" [disabled]="!page() || directoryBusy()">Previous directory page</button><button mat-button type="button" (click)="loadDirectory(page() + 1)" [disabled]="!hasNext() || directoryBusy()">Next directory page</button></div></div>
      }
    </section>
  `
})
export class AdminComponent {
  private http = inject(HttpClient);
  private session = inject(Session);
  private fb = inject(FormBuilder);
  summary = signal<AdminSummary | null>(null);
  summaryError = signal('');
  directory = signal<'customers' | 'accounts'>('customers');
  customer = signal<Customer | null>(null);
  customers = signal<Customer[]>([]);
  accounts = signal<ManagedAccount[]>([]);
  directoryBusy = signal(false);
  directoryError = signal('');
  hasNext = signal(false);
  page = signal(0);
  filters = this.fb.nonNullable.group({ q: '', status: '' });
  private applied = this.filters.getRawValue();
  private directoryRequest = 0;
  private detailRequest = 0;
  selectedId = signal<string | null>(null);
  detail = signal<Detail | null>(null);
  detailBusy = signal(false);
  detailError = signal('');
  notice = signal('');
  action = signal<Action | null>(null);
  saving = signal(false);
  reason = this.fb.nonNullable.control('');
  money = rupees;

  constructor() { void this.loadSummary(); void this.loadDirectory(0); }

  async loadSummary(): Promise<void> {
    this.summaryError.set('');
    try { this.summary.set(await firstValueFrom(this.http.get<AdminSummary>('/api/v1/admin/summary'))); }
    catch (error) { this.summaryError.set(errorMessage(error)); }
  }

  show(directory: 'customers' | 'accounts', customer?: Customer): void {
    this.directory.set(directory);
    this.customer.set(customer ?? null);
    this.clearSearch();
  }

  clearSearch(): void { this.filters.reset(); this.search(); }
  search(): void { this.applied = this.filters.getRawValue(); void this.loadDirectory(0); }

  async loadDirectory(page: number): Promise<void> {
    const request = ++this.directoryRequest;
    this.directoryBusy.set(true);
    this.directoryError.set('');
    let params = new HttpParams().set('page', page).set('q', this.applied.q.trim());
    try {
      if (this.directory() === 'customers') {
        const data = await firstValueFrom(this.http.get<Slice<Customer>>('/api/v1/admin/customers', { params }));
        if (request !== this.directoryRequest) return;
        this.customers.set(data.items); this.hasNext.set(data.hasNext);
      } else {
        if (this.applied.status) params = params.set('status', this.applied.status);
        const customer = this.customer();
        if (customer) params = params.set('customerId', customer.id);
        const data = await firstValueFrom(this.http.get<Slice<ManagedAccount>>('/api/v1/admin/accounts', { params }));
        if (request !== this.directoryRequest) return;
        this.accounts.set(data.items); this.hasNext.set(data.hasNext);
      }
      this.page.set(page);
    } catch (error) {
      if (request === this.directoryRequest) {
        this.directoryError.set(errorMessage(error));
        this.customers.set([]); this.accounts.set([]); this.hasNext.set(false);
      }
    } finally { if (request === this.directoryRequest) this.directoryBusy.set(false); }
  }

  async openDetail(id: string, notice = ''): Promise<void> {
    const request = ++this.detailRequest;
    this.selectedId.set(id); this.detail.set(null); this.detailError.set('');
    this.notice.set(notice); this.action.set(null); this.detailBusy.set(true);
    try {
      const data = await firstValueFrom(this.http.get<Detail>(`/api/v1/admin/accounts/${id}`));
      if (request === this.detailRequest) this.detail.set(data);
    } catch (error) {
      if (request === this.detailRequest) this.detailError.set(errorMessage(error));
    } finally { if (request === this.detailRequest) this.detailBusy.set(false); }
  }

  leaveDetail(): void {
    this.detailRequest++;
    this.selectedId.set(null);
    void this.loadDirectory(0);
  }

  isZero(balance: string): boolean { return /^0(?:\.0+)?$/.test(balance); }
  actionLabel(action: Action): string { return { FREEZE: 'Freeze account', UNFREEZE: 'Unfreeze account', CLOSE: 'Close account' }[action]; }
  begin(action: Action): void { this.action.set(action); this.reason.reset(); this.notice.set(''); this.detailError.set(''); }

  async changeStatus(action: Action): Promise<void> {
    const id = this.selectedId();
    const reason = this.reason.value.trim();
    if (!id || !reason || this.saving()) return;
    this.saving.set(true); this.detailError.set('');
    try {
      await this.session.refreshCsrf();
      await firstValueFrom(this.http.post(`/api/v1/admin/accounts/${id}/status`, { action, reason }));
      const message = { FREEZE: 'Account frozen.', UNFREEZE: 'Account unfrozen.', CLOSE: 'Account closed.' }[action];
      await Promise.all([this.openDetail(id, message), this.loadSummary()]);
    } catch (error) { this.detailError.set(errorMessage(error)); }
    finally { this.saving.set(false); }
  }
}
