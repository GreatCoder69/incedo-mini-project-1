import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { WorkspaceComponent } from './app';
import { Session } from './core';

const authenticated: CanActivateFn = async route => {
  const session = inject(Session); const router = inject(Router);
  try {
    const user = await session.restore();
    if (!user) return router.createUrlTree(['/login']);
    if (route.data['role'] && user.role !== route.data['role']) return router.createUrlTree([user.role === 'ADMIN' ? '/admin' : '/dashboard']);
    return true;
  } catch { return router.createUrlTree(['/login'], { queryParams: { unavailable: '1' } }); }
};

const signedOutOnly: CanActivateFn = async () => {
  const session = inject(Session);
  const router = inject(Router);
  try {
    const user = await session.restore();
    return user ? router.createUrlTree([user.role === 'ADMIN' ? '/admin' : '/dashboard']) : true;
  } catch {
    // Keep sign-in available while the backend is restarting or unreachable.
    return true;
  }
};

export const routes: Routes = [
  { path: 'login', canActivate: [signedOutOnly], loadComponent: () => import('./login').then(m => m.LoginComponent) },
  { path: 'register', canActivate: [signedOutOnly], loadComponent: () => import('./registration').then(m => m.RegistrationComponent) },
  { path: '', component: WorkspaceComponent, children: [
    { path: 'dashboard', canActivate: [authenticated], data: { role: 'CUSTOMER' }, loadComponent: () => import('./dashboard').then(m => m.DashboardComponent) },
    { path: 'accounts/:id', canActivate: [authenticated], data: { role: 'CUSTOMER' }, loadComponent: () => import('./account-detail').then(m => m.AccountDetailComponent) },
    { path: 'admin', canActivate: [authenticated], data: { role: 'ADMIN' }, loadComponent: () => import('./admin').then(m => m.AdminComponent) },
    { path: 'admin/reports', canActivate: [authenticated], data: { role: 'ADMIN' }, loadComponent: () => import('./reports').then(m => m.ReportsComponent) }
  ] },
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: '**', redirectTo: 'dashboard' }
];
