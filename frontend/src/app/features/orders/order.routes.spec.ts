import { authGuard } from '../../core/auth.guard';
import { routes } from '../../app.routes';

describe('order routes', () => {
  it('protects order feature routes with the auth guard', () => {
    for (const path of ['orders', 'orders/new', 'orders/:id']) {
      const route = routes.find((entry) => entry.path === path);
      expect(route, path).toBeTruthy();
      expect(route?.canActivate).toEqual([authGuard]);
    }
  });
});
