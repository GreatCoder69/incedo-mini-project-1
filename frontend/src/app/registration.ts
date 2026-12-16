import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { firstValueFrom } from 'rxjs';
import { errorMessage, Session } from './core';

@Component({
  imports: [RouterLink, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <main class="registration-page">
      <a class="back-link" routerLink="/login">← Back to sign in</a>
      <section class="details-panel">
        <h1>Create a customer profile</h1>
        <p class="muted">Use a fictional name and email address for this demo.</p>
        <form [formGroup]="form" (ngSubmit)="register()">
          <mat-form-field appearance="outline"><mat-label>Full name</mat-label>
            <input matInput formControlName="displayName" autocomplete="name" maxlength="100">
            <mat-error>Enter a name.</mat-error>
          </mat-form-field>
          <mat-form-field appearance="outline"><mat-label>Email address</mat-label>
            <input matInput formControlName="email" type="email" autocomplete="username" maxlength="254">
            <mat-error>Enter a valid email address.</mat-error>
          </mat-form-field>
          <mat-form-field appearance="outline"><mat-label>Password</mat-label>
            <input matInput formControlName="password" type="password" autocomplete="new-password" maxlength="72">
            <mat-error>Use at least 12 characters.</mat-error>
            <mat-hint>Use 12 or more characters and a password you use only for this demo.</mat-hint>
          </mat-form-field>
          @if (error()) { <p class="alert error" role="alert">{{ error() }}</p> }
          <button mat-flat-button type="submit" class="login-submit" [disabled]="busy()">{{ busy() ? 'Creating profile…' : 'Create profile' }}</button>
        </form>
      </section>
    </main>
  `
})
export class RegistrationComponent {
  private http = inject(HttpClient);
  private session = inject(Session);
  private router = inject(Router);
  private fb = inject(FormBuilder);
  form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(72)]]
  });
  busy = signal(false);
  error = signal('');

  async register(): Promise<void> {
    if (this.busy()) return;
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.busy.set(true);
    this.error.set('');
    const details = this.form.getRawValue();
    try {
      await this.session.refreshCsrf();
      await firstValueFrom(this.http.post('/api/v1/auth/register', details));
      this.form.controls.password.reset();
      await this.router.navigate(['/login'], { queryParams: { registered: '1' } });
    } catch (error) { this.error.set(errorMessage(error)); }
    finally { this.busy.set(false); }
  }
}
