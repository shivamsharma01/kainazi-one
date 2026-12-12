import { authGuard } from '../../core/auth.guard';
import { findShellChild, shellRoute } from '../../app.routes.helpers';

describe('inventory routes', () => {
  it('protects inventory feature routes with the auth guard', () => {
    expect(shellRoute().canActivate).toEqual([authGuard]);
    const inventoryPaths = [
      'inventory',
      'inventory/receive',
      'inventory/issue',
      'inventory/adjust',
      'inventory/reservations',
      'inventory/movements',
      'inventory/skus/:skuId',
      'inventory/warehouses/:warehouseId',
    ];
    for (const path of inventoryPaths) {
      const route = findShellChild(path);
      expect(route, path).toBeTruthy();
      expect(route?.loadComponent).toBeTruthy();
    }
  });
});
