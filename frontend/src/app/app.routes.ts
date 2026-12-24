import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    title: 'Shows | Butaca',
    loadComponent: () => import('./features/shows/show-list-page').then((m) => m.ShowListPage),
  },
];
