import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Session, errorMessage } from './core';

@Component({
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink],
  template: `
    <div class="login-layout">
      <section class="login-story" aria-label="Welcome to InceVault">
        <a class="brand" href="/login"><span class="brand-mark" aria-hidden="true">✦</span> InceVault</a>
        <div class="story-content"><span class="eyebrow">A LITTLE CLARITY GOES A LONG WAY</span><h1>Your money.<br>Your direction.</h1><p>A thoughtful space to manage your accounts.<br>Simple by design. Clear at every step.</p>
          <div class="orbit-art" aria-hidden="true"><div class="orbit orbit-one"></div><div class="orbit orbit-two"></div><span class="orbit-node"></span></div>
          <p class="art-caption">{{ attribution }}</p>
        </div>
      </section>
      <main class="login-form-panel">
        <div class="login-form-wrap"><h2>Sign in to InceVault</h2><p class="muted">Access your banking workspace.</p>
          @if (expired) { <div class="alert info" role="status">Your session has expired. Please sign in again.</div> }
          @if (registered) { <div class="alert info" role="status">Profile created. You can now sign in.</div> }
          @if (unavailable) { <div class="alert error" role="alert">The service could not be reached. Please try again shortly.</div> }
          <form [formGroup]="form" (ngSubmit)="submit()">
            <mat-form-field appearance="outline"><mat-label>Email address</mat-label><input matInput formControlName="email" type="email" autocomplete="username" maxlength="254" placeholder="you@example.com">@if (form.controls.email.invalid) { <mat-error>Enter a valid email address.</mat-error> }</mat-form-field>
            <mat-form-field appearance="outline"><mat-label>Password</mat-label><input matInput formControlName="password" [type]="showPassword() ? 'text' : 'password'" autocomplete="current-password" maxlength="128"><button mat-button matSuffix type="button" (click)="showPassword.set(!showPassword())" [attr.aria-label]="showPassword() ? 'Hide password' : 'Show password'">{{ showPassword() ? 'Hide' : 'Show' }}</button><mat-error>Enter your password.</mat-error></mat-form-field>
            @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
            <button mat-flat-button type="submit" class="login-submit" [disabled]="busy()">{{ busy() ? 'Signing in…' : 'Sign in to InceVault' }} <span aria-hidden="true">↗</span></button>
          </form>
          <div class="demo-note"><p><a class="action-link" routerLink="/register">Create a customer profile</a></p></div>
        </div>
        <footer class="mobile-credit">{{ attribution }}</footer>
      </main>
    </div>
  `
})
export class LoginComponent {
  protected readonly attribution = 'Created by Arshabrata Bhaumik as part of Incedo’s Northstar Learning Program.';
  private fb = inject(FormBuilder); private session = inject(Session); private router = inject(Router);
  private route = inject(ActivatedRoute);
  expired = this.route.snapshot.queryParamMap.has('expired');
  registered = this.route.snapshot.queryParamMap.has('registered');
  unavailable = this.route.snapshot.queryParamMap.has('unavailable');
  form = this.fb.nonNullable.group({ email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]], password: ['', Validators.required] });
  busy = signal(false); error = signal(''); showPassword = signal(false);
  async submit(): Promise<void> {
    if (this.form.invalid || this.busy()) { this.form.markAllAsTouched(); return; }
    this.busy.set(true); this.error.set('');
    try {
      const { email, password } = this.form.getRawValue();
      const user = await this.session.login(email, password);
      this.form.controls.password.reset();
      await this.router.navigate([user.role === 'ADMIN' ? '/admin' : '/dashboard']);
    } catch (error) { this.error.set(errorMessage(error)); }
    finally { this.busy.set(false); }
  }
}
