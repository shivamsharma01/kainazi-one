import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'home' },
  {
    path: 'login',
    loadComponent: () => import('./features/auth/login').then((m) => m.LoginPage),
  },
  {
    path: 'register',
    loadComponent: () => import('./features/auth/register').then((m) => m.RegisterPage),
  },
  {
    path: 'home',
    canActivate: [authGuard],
    loadComponent: () => import('./features/home/home').then((m) => m.HomePage),
  },
  {
    path: 'products',
    canActivate: [authGuard],
    loadComponent: () => import('./features/products/product-list').then((m) => m.ProductListPage),
  },
  {
    path: 'products/new',
    canActivate: [authGuard],
    loadComponent: () => import('./features/products/product-form').then((m) => m.ProductFormPage),
  },
  {
    path: 'products/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/products/product-detail').then((m) => m.ProductDetailPage),
  },
  {
    path: 'skus/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/products/sku-detail').then((m) => m.SkuDetailPage),
  },
  {
    path: 'channels',
    canActivate: [authGuard],
    loadComponent: () => import('./features/channels/channel-list').then((m) => m.ChannelListPage),
  },
  {
    path: 'channels/new',
    canActivate: [authGuard],
    loadComponent: () => import('./features/channels/channel-form').then((m) => m.ChannelFormPage),
  },
  {
    path: 'channels/:id/edit',
    canActivate: [authGuard],
    loadComponent: () => import('./features/channels/channel-form').then((m) => m.ChannelFormPage),
  },
  {
    path: 'channels/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/channels/channel-detail').then((m) => m.ChannelDetailPage),
  },
  { path: '**', redirectTo: 'home' },
];
