import { authGuard } from '../../core/auth.guard';
import { findShellChild, shellRoute } from '../../app.routes.helpers';

describe('order routes', () => {
  it('protects order feature routes with the auth guard', () => {
    expect(shellRoute().canActivate).toEqual([authGuard]);
    for (const path of ['orders', 'orders/new', 'orders/:id']) {
      const route = findShellChild(path);
      expect(route, path).toBeTruthy();
      expect(route?.loadComponent).toBeTruthy();
    }
  });
});
