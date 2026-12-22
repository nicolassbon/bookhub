import { Routes } from '@angular/router';
import { guestGuard, authGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./features/home/home').then(m => m.HomeComponent)
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login').then(m => m.LoginComponent)
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register').then(m => m.RegisterComponent)
  },
  {
    path: 'forgot-password',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/forgot-password').then(m => m.ForgotPasswordComponent)
  },
  {
    // Open to everyone: the emailed link must work even with a session open.
    path: 'reset-password',
    loadComponent: () => import('./features/auth/reset-password').then(m => m.ResetPasswordComponent)
  },
  {
    path: 'catalog',
    loadComponent: () => import('./features/catalog/catalog-search').then(m => m.CatalogSearchComponent)
  },
  {
    path: 'catalog/books/:id',
    loadComponent: () => import('./features/catalog/book-detail').then(m => m.BookDetailComponent)
  },
  {
    path: 'library',
    data: { offline: true },
    canActivate: [authGuard],
    loadComponent: () => import('./features/library/library-list').then(m => m.LibraryListComponent)
  },
  {
    path: 'library/:entryId/read',
    data: { offline: true },
    canActivate: [authGuard],
    loadComponent: () => import('./features/reader/reader').then(m => m.ReaderComponent)
  },
  {
    path: 'profile',
    canActivate: [authGuard],
    loadComponent: () => import('./features/profile/profile').then(m => m.ProfileComponent)
  },
  {
    path: 'notifications',
    canActivate: [authGuard],
    loadComponent: () => import('./features/notifications/notifications').then(m => m.NotificationsComponent)
  },
  {
    path: '**',
    redirectTo: ''
  }
];
