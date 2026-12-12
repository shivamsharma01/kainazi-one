import { authGuard } from '../../core/auth.guard';
import { findShellChild, shellRoute } from '../../app.routes.helpers';

describe('fulfillment routes', () => {
  it('protects fulfillment routes with the auth guard', () => {
    expect(shellRoute().canActivate).toEqual([authGuard]);
    for (const path of ['fulfillment', 'fulfillment/:id']) {
      const route = findShellChild(path);
      expect(route, path).toBeTruthy();
      expect(route?.loadComponent).toBeTruthy();
    }
  });
});
