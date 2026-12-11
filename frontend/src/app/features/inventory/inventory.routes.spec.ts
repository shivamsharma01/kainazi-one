import { authGuard } from '../../core/auth.guard';
import { routes } from '../../app.routes';

describe('inventory routes', () => {
  it('protects inventory feature routes with the auth guard', () => {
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
      const route = routes.find((entry) => entry.path === path);
      expect(route, path).toBeTruthy();
      expect(route?.canActivate).toEqual([authGuard]);
    }
  });
});
