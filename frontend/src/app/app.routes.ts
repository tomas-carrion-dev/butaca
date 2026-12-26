import { Routes } from '@angular/router';
import { completeLogin, roleGuard } from './core/auth/guards';

export const routes: Routes = [
  {
    path: '',
    title: 'Shows | Butaca',
    loadComponent: () => import('./features/shows/show-list-page').then((m) => m.ShowListPage),
  },
  {
    path: 'shows/:showId',
    title: 'Show | Butaca',
    loadComponent: () => import('./features/shows/show-page').then((m) => m.ShowPage),
  },
  {
    path: 'shows/:showId/sections/:sectionId',
    title: 'Choose your places | Butaca',
    canActivate: [roleGuard('buyer')],
    loadComponent: () =>
      import('./features/checkout/choose-places-page').then((m) => m.ChoosePlacesPage),
  },
  {
    path: 'holds/:holdId',
    title: 'Your places | Butaca',
    canActivate: [roleGuard('buyer')],
    loadComponent: () => import('./features/checkout/hold-page').then((m) => m.HoldPage),
  },
  {
    path: 'tickets',
    title: 'My tickets | Butaca',
    canActivate: [roleGuard('buyer')],
    loadComponent: () => import('./features/tickets/tickets-page').then((m) => m.TicketsPage),
  },
  {
    path: 'orders',
    title: 'Your purchases | Butaca',
    canActivate: [roleGuard('buyer')],
    loadComponent: () => import('./features/tickets/orders-page').then((m) => m.OrdersPage),
  },
  {
    path: 'orders/:orderId',
    title: 'Your purchase | Butaca',
    canActivate: [roleGuard('buyer')],
    loadComponent: () => import('./features/checkout/order-page').then((m) => m.OrderPage),
  },
  {
    path: 'check-in',
    title: 'Check-in | Butaca',
    canActivate: [roleGuard('gate-staff')],
    loadComponent: () =>
      import('./features/check-in/choose-show-page').then((m) => m.ChooseShowPage),
  },
  {
    path: 'check-in/:showId',
    title: 'Check-in | Butaca',
    canActivate: [roleGuard('gate-staff')],
    loadComponent: () => import('./features/check-in/check-in-page').then((m) => m.CheckInPage),
  },
  { path: 'signed-in', canActivate: [completeLogin], children: [] },
  {
    path: 'login-failed',
    title: 'Login failed | Butaca',
    loadComponent: () => import('./core/auth/login-failed-page').then((m) => m.LoginFailedPage),
  },
  {
    path: 'forbidden',
    title: 'No permission | Butaca',
    loadComponent: () => import('./core/auth/forbidden-page').then((m) => m.ForbiddenPage),
  },
];
