import { authGuard } from '../../core/auth.guard';
import { routes } from '../../app.routes';

describe('fulfillment routes', () => {
  it('protects fulfillment routes with the auth guard', () => {
    for (const path of ['fulfillment', 'fulfillment/:id']) {
      const route = routes.find((entry) => entry.path === path);
      expect(route, path).toBeTruthy();
      expect(route?.canActivate).toEqual([authGuard]);
    }
  });
});
