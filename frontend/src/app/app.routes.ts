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
    path: 'warehouses',
    canActivate: [authGuard],
    loadComponent: () => import('./features/warehouses/warehouse-list').then((m) => m.WarehouseListPage),
  },
  {
    path: 'warehouses/new',
    canActivate: [authGuard],
    loadComponent: () => import('./features/warehouses/warehouse-form').then((m) => m.WarehouseFormPage),
  },
  {
    path: 'warehouses/:id/edit',
    canActivate: [authGuard],
    loadComponent: () => import('./features/warehouses/warehouse-form').then((m) => m.WarehouseFormPage),
  },
  {
    path: 'warehouses/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/warehouses/warehouse-detail').then((m) => m.WarehouseDetailPage),
  },
  {
    path: 'inventory',
    canActivate: [authGuard],
    loadComponent: () => import('./features/inventory/inventory-list').then((m) => m.InventoryListPage),
  },
  {
    path: 'inventory/receive',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/inventory/inventory-stock-form').then((m) => m.InventoryStockFormPage),
  },
  {
    path: 'inventory/issue',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/inventory/inventory-stock-form').then((m) => m.InventoryStockFormPage),
  },
  {
    path: 'inventory/adjust',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/inventory/inventory-stock-form').then((m) => m.InventoryStockFormPage),
  },
  {
    path: 'inventory/reservations',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/inventory/inventory-reservations').then((m) => m.InventoryReservationsPage),
  },
  {
    path: 'inventory/movements',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/inventory/inventory-movements').then((m) => m.InventoryMovementsPage),
  },
  {
    path: 'inventory/skus/:skuId',
    canActivate: [authGuard],
    loadComponent: () => import('./features/inventory/inventory-list').then((m) => m.InventoryListPage),
  },
  {
    path: 'inventory/warehouses/:warehouseId',
    canActivate: [authGuard],
    loadComponent: () => import('./features/inventory/inventory-list').then((m) => m.InventoryListPage),
  },
  {
    path: 'orders',
    canActivate: [authGuard],
    loadComponent: () => import('./features/orders/order-list').then((m) => m.OrderListPage),
  },
  {
    path: 'orders/new',
    canActivate: [authGuard],
    loadComponent: () => import('./features/orders/order-form').then((m) => m.OrderFormPage),
  },
  {
    path: 'orders/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/orders/order-detail').then((m) => m.OrderDetailPage),
  },
  {
    path: 'order-ops/batches',
    canActivate: [authGuard],
    loadComponent: () => import('./features/orders/batch-list').then((m) => m.BatchListPage),
  },
  {
    path: 'order-ops/batches/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/orders/batch-detail').then((m) => m.BatchDetailPage),
  },
  {
    path: 'order-ops/exceptions',
    canActivate: [authGuard],
    loadComponent: () => import('./features/orders/exception-list').then((m) => m.ExceptionListPage),
  },
  {
    path: 'fulfillment',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/fulfillment/fulfillment-list').then((m) => m.FulfillmentListPage),
  },
  {
    path: 'fulfillment/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/fulfillment/fulfillment-detail').then((m) => m.FulfillmentDetailPage),
  },
  {
    path: 'shipping',
    canActivate: [authGuard],
    loadComponent: () => import('./features/shipping/shipment-list').then((m) => m.ShipmentListPage),
  },
  {
    path: 'shipping/couriers',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/shipping/courier-config-list').then((m) => m.CourierConfigListPage),
  },
  {
    path: 'shipping/couriers/new',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/shipping/courier-config-form').then((m) => m.CourierConfigFormPage),
  },
  {
    path: 'shipping/couriers/:id/edit',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/shipping/courier-config-form').then((m) => m.CourierConfigFormPage),
  },
  {
    path: 'shipping/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/shipping/shipment-detail').then((m) => m.ShipmentDetailPage),
  },
  {
    path: 'returns',
    canActivate: [authGuard],
    loadComponent: () => import('./features/returns/return-list').then((m) => m.ReturnListPage),
  },
  {
    path: 'returns/new',
    canActivate: [authGuard],
    loadComponent: () => import('./features/returns/return-create').then((m) => m.ReturnCreatePage),
  },
  {
    path: 'returns/rto',
    canActivate: [authGuard],
    loadComponent: () => import('./features/returns/return-create').then((m) => m.ReturnCreatePage),
  },
  {
    path: 'returns/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/returns/return-detail').then((m) => m.ReturnDetailPage),
  },
  {
    path: 'marketplace',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/marketplace/marketplace-ops').then((m) => m.MarketplaceOpsPage),
  },
  {
    path: 'marketplace/myntra',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/marketplace/myntra-list').then((m) => m.MyntraListPage),
  },
  {
    path: 'marketplace/myntra/:connectionId',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/marketplace/myntra-detail').then((m) => m.MyntraDetailPage),
  },
  {
    path: 'marketplace/myntra/:connectionId/tag-loops',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/marketplace/tag-loop-workflow').then((m) => m.TagLoopWorkflowPage),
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
