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
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./shared/app-shell').then((m) => m.AppShell),
    children: [
      {
        path: 'home',
        loadComponent: () => import('./features/home/home').then((m) => m.HomePage),
      },
      {
        path: 'products',
        loadComponent: () => import('./features/products/product-list').then((m) => m.ProductListPage),
      },
      {
        path: 'products/new',
        loadComponent: () => import('./features/products/product-form').then((m) => m.ProductFormPage),
      },
      {
        path: 'products/:id',
        loadComponent: () =>
          import('./features/products/product-detail').then((m) => m.ProductDetailPage),
      },
      {
        path: 'skus/:id',
        loadComponent: () => import('./features/products/sku-detail').then((m) => m.SkuDetailPage),
      },
      {
        path: 'warehouses',
        loadComponent: () =>
          import('./features/warehouses/warehouse-list').then((m) => m.WarehouseListPage),
      },
      {
        path: 'warehouses/new',
        loadComponent: () =>
          import('./features/warehouses/warehouse-form').then((m) => m.WarehouseFormPage),
      },
      {
        path: 'warehouses/:id/edit',
        loadComponent: () =>
          import('./features/warehouses/warehouse-form').then((m) => m.WarehouseFormPage),
      },
      {
        path: 'warehouses/:id',
        loadComponent: () =>
          import('./features/warehouses/warehouse-detail').then((m) => m.WarehouseDetailPage),
      },
      {
        path: 'inventory',
        loadComponent: () =>
          import('./features/inventory/inventory-list').then((m) => m.InventoryListPage),
      },
      {
        path: 'inventory/receive',
        loadComponent: () =>
          import('./features/inventory/inventory-stock-form').then((m) => m.InventoryStockFormPage),
      },
      {
        path: 'inventory/issue',
        loadComponent: () =>
          import('./features/inventory/inventory-stock-form').then((m) => m.InventoryStockFormPage),
      },
      {
        path: 'inventory/adjust',
        loadComponent: () =>
          import('./features/inventory/inventory-stock-form').then((m) => m.InventoryStockFormPage),
      },
      {
        path: 'inventory/reservations',
        loadComponent: () =>
          import('./features/inventory/inventory-reservations').then(
            (m) => m.InventoryReservationsPage,
          ),
      },
      {
        path: 'inventory/movements',
        loadComponent: () =>
          import('./features/inventory/inventory-movements').then((m) => m.InventoryMovementsPage),
      },
      {
        path: 'inventory/skus/:skuId',
        loadComponent: () =>
          import('./features/inventory/inventory-list').then((m) => m.InventoryListPage),
      },
      {
        path: 'inventory/warehouses/:warehouseId',
        loadComponent: () =>
          import('./features/inventory/inventory-list').then((m) => m.InventoryListPage),
      },
      {
        path: 'orders',
        loadComponent: () => import('./features/orders/order-list').then((m) => m.OrderListPage),
      },
      {
        path: 'orders/new',
        loadComponent: () => import('./features/orders/order-form').then((m) => m.OrderFormPage),
      },
      {
        path: 'orders/:id',
        loadComponent: () => import('./features/orders/order-detail').then((m) => m.OrderDetailPage),
      },
      {
        path: 'order-ops/batches',
        loadComponent: () => import('./features/orders/batch-list').then((m) => m.BatchListPage),
      },
      {
        path: 'order-ops/batches/:id',
        loadComponent: () => import('./features/orders/batch-detail').then((m) => m.BatchDetailPage),
      },
      {
        path: 'order-ops/exceptions',
        loadComponent: () =>
          import('./features/orders/exception-list').then((m) => m.ExceptionListPage),
      },
      {
        path: 'fulfillment',
        loadComponent: () =>
          import('./features/fulfillment/fulfillment-list').then((m) => m.FulfillmentListPage),
      },
      {
        path: 'fulfillment/:id',
        loadComponent: () =>
          import('./features/fulfillment/fulfillment-detail').then((m) => m.FulfillmentDetailPage),
      },
      {
        path: 'shipping',
        loadComponent: () =>
          import('./features/shipping/shipment-list').then((m) => m.ShipmentListPage),
      },
      {
        path: 'shipping/couriers',
        loadComponent: () =>
          import('./features/shipping/courier-config-list').then((m) => m.CourierConfigListPage),
      },
      {
        path: 'shipping/couriers/new',
        loadComponent: () =>
          import('./features/shipping/courier-config-form').then((m) => m.CourierConfigFormPage),
      },
      {
        path: 'shipping/couriers/:id/edit',
        loadComponent: () =>
          import('./features/shipping/courier-config-form').then((m) => m.CourierConfigFormPage),
      },
      {
        path: 'shipping/:id',
        loadComponent: () =>
          import('./features/shipping/shipment-detail').then((m) => m.ShipmentDetailPage),
      },
      {
        path: 'returns',
        loadComponent: () => import('./features/returns/return-list').then((m) => m.ReturnListPage),
      },
      {
        path: 'returns/new',
        loadComponent: () =>
          import('./features/returns/return-create').then((m) => m.ReturnCreatePage),
      },
      {
        path: 'returns/rto',
        loadComponent: () =>
          import('./features/returns/return-create').then((m) => m.ReturnCreatePage),
      },
      {
        path: 'returns/:id',
        loadComponent: () =>
          import('./features/returns/return-detail').then((m) => m.ReturnDetailPage),
      },
      {
        path: 'marketplace',
        loadComponent: () =>
          import('./features/marketplace/marketplace-ops').then((m) => m.MarketplaceOpsPage),
      },
      {
        path: 'marketplace/myntra',
        loadComponent: () =>
          import('./features/marketplace/myntra-list').then((m) => m.MyntraListPage),
      },
      {
        path: 'marketplace/myntra/:connectionId',
        loadComponent: () =>
          import('./features/marketplace/myntra-detail').then((m) => m.MyntraDetailPage),
      },
      {
        path: 'marketplace/myntra/:connectionId/tag-loops',
        loadComponent: () =>
          import('./features/marketplace/tag-loop-workflow').then((m) => m.TagLoopWorkflowPage),
      },
      {
        path: 'channels',
        loadComponent: () => import('./features/channels/channel-list').then((m) => m.ChannelListPage),
      },
      {
        path: 'channels/new',
        loadComponent: () => import('./features/channels/channel-form').then((m) => m.ChannelFormPage),
      },
      {
        path: 'channels/:id/edit',
        loadComponent: () => import('./features/channels/channel-form').then((m) => m.ChannelFormPage),
      },
      {
        path: 'channels/:id',
        loadComponent: () =>
          import('./features/channels/channel-detail').then((m) => m.ChannelDetailPage),
      },
    ],
  },
  { path: '**', redirectTo: 'home' },
];
