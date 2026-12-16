import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { Session, errorMessage } from './core';

@Component({
  selector: 'app-root', imports: [RouterOutlet], template: '<router-outlet />'
})
export class AppComponent {}

@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatButtonModule],
  template: `
    @if (session.user(); as user) {
      <a class="skip-link" href="#main-content">Skip to content</a>
      <div class="app-layout">
        <aside class="sidebar">
          <a class="brand" [routerLink]="user.role === 'ADMIN' ? '/admin' : '/dashboard'"><span class="brand-mark" aria-hidden="true">✦</span> northstar<span class="brand-dot">.</span></a>
          <div class="workspace-label">{{ user.role === 'ADMIN' ? 'BANK OPERATIONS' : 'PERSONAL BANKING' }}</div>
          <nav aria-label="Main navigation">
            <a class="nav-link" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: user.role === 'ADMIN' }" [routerLink]="user.role === 'ADMIN' ? '/admin' : '/dashboard'"><span aria-hidden="true">▦</span> Overview</a>
            @if (user.role === 'ADMIN') { <a class="nav-link" routerLink="/admin/reports" routerLinkActive="active">Reports</a> }
          </nav>
          <div class="sidebar-bottom"><span class="secure-dot"></span> Educational banking demo</div>
        </aside>
        <div class="workspace">
          <header class="topbar"><span class="breadcrumb">Workspace <span>/</span> {{ user.role === 'ADMIN' ? 'Administration' : 'Overview' }}</span><div class="user-menu"><span class="avatar">{{ user.displayName.slice(0, 1) }}</span><div><strong>{{ user.displayName }}</strong><span>{{ user.role === 'ADMIN' ? 'Administrator' : 'Personal account' }}</span></div><button mat-button (click)="logout()" [disabled]="leaving()">{{ leaving() ? 'Signing out…' : 'Sign out' }}</button></div></header>
          <main id="main-content" tabindex="-1">@if (logoutError()) { <div class="alert error" role="alert">{{ logoutError() }}</div> }<router-outlet /></main>
          <footer class="page-footer"><span>Northstar Banking</span><span>Demo environment · No real money</span></footer>
        </div>
      </div>
    }
  `
})
export class WorkspaceComponent {
  session = inject(Session); private router = inject(Router);
  leaving = signal(false); logoutError = signal('');
  async logout(): Promise<void> {
    this.leaving.set(true); this.logoutError.set('');
    try { await this.session.logout(); await this.router.navigate(['/login']); }
    catch (error) { this.logoutError.set(errorMessage(error)); }
    finally { this.leaving.set(false); }
  }
}
