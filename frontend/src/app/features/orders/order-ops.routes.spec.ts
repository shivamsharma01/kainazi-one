import { routes } from '../../app.routes';

describe('order ops routes', () => {
  it('protects batch and exception routes', () => {
    for (const path of ['order-ops/batches', 'order-ops/batches/:id', 'order-ops/exceptions']) {
      const route = routes.find((entry) => entry.path === path);
      expect(route?.canActivate?.length).toBeGreaterThan(0);
      expect(route?.loadComponent).toBeTruthy();
    }
  });
});
