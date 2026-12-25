import { Routes } from '@angular/router';
import { completeLogin } from './core/auth/guards';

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
