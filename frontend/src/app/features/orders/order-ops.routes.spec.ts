import { authGuard } from '../../core/auth.guard';
import { findShellChild, shellRoute } from '../../app.routes.helpers';

describe('order ops routes', () => {
  it('protects batch and exception routes', () => {
    expect(shellRoute().canActivate).toEqual([authGuard]);
    for (const path of ['order-ops/batches', 'order-ops/batches/:id', 'order-ops/exceptions']) {
      const route = findShellChild(path);
      expect(route?.loadComponent).toBeTruthy();
    }
  });
});
