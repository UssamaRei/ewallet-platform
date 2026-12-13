import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';
import { HomePage } from './pages/home/home-page';

export const routes: Routes = [
  { path: '', component: HomePage, title: 'eWallet' },
  {
    path: 'accounts',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/accounts/accounts-page').then((m) => m.AccountsPage),
    title: 'My accounts · eWallet',
  },
  {
    path: 'transfers',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/transfers/transfers-page').then((m) => m.TransfersPage),
    title: 'Transfers · eWallet',
  },
  {
    path: 'notifications',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./pages/notifications/notifications-page').then((m) => m.NotificationsPage),
    title: 'Notifications · eWallet',
  },
  { path: '**', redirectTo: '' },
];
