import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DatePipe } from '@angular/common';
import { Component, inject, input, OnInit, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { firstValueFrom, timeout } from 'rxjs';
import { Account, errorMessage, rupees, Session } from './core';

type Operation = 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER';
interface Command { operation: Operation; amount: string; destinationAccountNumber: string | null; }
interface Pending { key: string; command: Command; }
interface Receipt {
  reference: string;
  operation: Operation;
  accountNumber: string;
  destinationAccountNumber: string | null;
  amount: string;
  balanceAfter: string;
  postedAt: string;
}

@Component({
  selector: 'app-money-form',
  imports: [ReactiveFormsModule, DatePipe, MatButtonModule],
  template: `
    <section class="details-panel money-panel" aria-labelledby="money-title">
      <h2 id="money-title">Move money</h2>
      <p class="muted">Simulated transactions in INR. The limit is ₹1,00,000 per transaction.</p>
      @if (receipt(); as r) {
        <div class="receipt" role="status">
          <h3>{{ label(r.operation) }} complete</h3>
          <dl>
            <div><dt>Reference</dt><dd data-testid="receipt-reference">{{ r.reference }}</dd></div>
            <div><dt>Amount</dt><dd>{{ money(r.amount) }}</dd></div>
            @if (r.destinationAccountNumber) { <div><dt>Destination account</dt><dd>{{ r.destinationAccountNumber }}</dd></div> }
            <div><dt>Balance after this transaction</dt><dd>{{ money(r.balanceAfter) }}</dd></div>
            <div><dt>Posted (IST)</dt><dd>{{ r.postedAt | date:'d MMM y, h:mm:ss a':'+0530' }}</dd></div>
          </dl>
        </div>
      }
      @if (error()) { <p class="alert error" role="alert">{{ error() }}</p> }
      @if (pending(); as p) {
        <div class="transaction-review">
          <h3>{{ uncertain() ? 'Check transaction result' : 'Review transaction' }}</h3>
          <dl>
            <div><dt>Operation</dt><dd>{{ label(p.command.operation) }}</dd></div>
            <div><dt>Account</dt><dd>{{ account().accountNumber }}</dd></div>
            @if (p.command.destinationAccountNumber) { <div><dt>Destination account</dt><dd>{{ p.command.destinationAccountNumber }}</dd></div> }
            <div><dt>Amount</dt><dd>{{ money(p.command.amount) }}</dd></div>
          </dl>
          <div class="transaction-actions">
            @if (!uncertain()) { <button mat-button type="button" (click)="pending.set(null)" [disabled]="busy()">Edit transaction</button> }
            <button mat-flat-button type="button" (click)="submit(p)" [disabled]="busy()">{{ busy() ? 'Submitting…' : uncertain() ? 'Retry same transaction' : 'Confirm transaction' }}</button>
          </div>
        </div>
      } @else if (account().status === 'ACTIVE') {
        <form [formGroup]="form" (ngSubmit)="review()">
          <div class="transaction-fields">
            <div class="form-field"><label for="operation-type">Transaction type</label>
              <select id="operation-type" formControlName="operation"><option value="DEPOSIT">Deposit</option><option value="WITHDRAWAL">Withdraw</option><option value="TRANSFER">Transfer</option></select>
            </div>
            <div class="form-field"><label for="transaction-amount">Amount (₹)</label>
              <input id="transaction-amount" formControlName="amount" inputmode="decimal" maxlength="9" placeholder="0.00">
            </div>
            @if (form.controls.operation.value === 'TRANSFER') {
              <div class="form-field"><label for="destination-number">Destination account number</label>
                <input id="destination-number" formControlName="destination" inputmode="numeric" maxlength="12" autocomplete="off">
              </div>
            }
          </div>
          <button mat-flat-button type="submit">Review transaction</button>
        </form>
      } @else { <p>Money movements require an active account.</p> }
    </section>
  `
})
export class MoneyForm implements OnInit {
  private http = inject(HttpClient);
  private session = inject(Session);
  private fb = inject(FormBuilder);
  account = input.required<Account>();
  completed = output<void>();
  pending = signal<Pending | null>(null);
  receipt = signal<Receipt | null>(null);
  busy = signal(false);
  uncertain = signal(false);
  error = signal('');
  money = rupees;
  form = this.fb.nonNullable.group({
    operation: this.fb.nonNullable.control<Operation>('DEPOSIT'),
    amount: ['', [Validators.required, Validators.pattern(/^\d{1,6}(\.\d{1,2})?$/)]],
    destination: ['']
  });

  private get storageKey(): string { return `northstar:pending:${this.session.user()?.id}:${this.account().id}`; }

  ngOnInit(): void {
    try {
      const saved = sessionStorage.getItem(this.storageKey);
      if (saved) {
        this.pending.set(JSON.parse(saved) as Pending);
        this.reportUncertain();
      }
    } catch { /* The current tab can still retry in memory if storage is unavailable. */ }
  }

  label(operation: Operation): string {
    return { DEPOSIT: 'Deposit', WITHDRAWAL: 'Withdrawal', TRANSFER: 'Transfer' }[operation];
  }

  review(): void {
    this.receipt.set(null);
    this.error.set('');
    const { operation, amount, destination } = this.form.getRawValue();
    if (this.form.invalid || Number(amount) <= 0 || Number(amount) > 100000) {
      this.error.set('Enter ₹0.01 to ₹1,00,000.00 with no more than two decimal places.');
      return;
    }
    if (operation === 'TRANSFER' && !/^\d{12}$/.test(destination)) {
      this.error.set('Enter a 12-digit destination account number.');
      return;
    }
    if (operation === 'TRANSFER' && destination === this.account().accountNumber) {
      this.error.set('Choose a different destination account.');
      return;
    }
    this.pending.set({ key: crypto.randomUUID(), command: {
      operation, amount, destinationAccountNumber: operation === 'TRANSFER' ? destination : null
    } });
  }

  async submit(pending: Pending): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try { sessionStorage.setItem(this.storageKey, JSON.stringify(pending)); } catch { /* Same-tab retry still works. */ }
    try {
      await this.session.refreshCsrf();
      const receipt = await firstValueFrom(this.http.post<Receipt>(`/api/v1/accounts/${this.account().id}/transactions`,
        pending.command, { headers: { 'Idempotency-Key': pending.key } }).pipe(timeout(20000)));
      this.clearPending();
      this.receipt.set(receipt);
      this.form.patchValue({ amount: '', destination: '' });
      this.completed.emit();
    } catch (error) {
      if (!(error instanceof HttpErrorResponse) || error.status < 400 || error.status >= 500 || [401, 403, 408, 429].includes(error.status)) {
        this.reportUncertain();
      } else {
        this.clearPending();
        this.error.set(errorMessage(error));
      }
    } finally { this.busy.set(false); }
  }

  private reportUncertain(): void {
    this.uncertain.set(true);
    this.error.set('The result could not be confirmed. Retry this same transaction to check its result without posting it twice.');
  }

  private clearPending(): void {
    try { sessionStorage.removeItem(this.storageKey); } catch { /* Nothing to clear if storage is unavailable. */ }
    this.pending.set(null);
    this.uncertain.set(false);
  }
}
