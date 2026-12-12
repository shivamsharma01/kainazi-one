import { authGuard } from '../../core/auth.guard';
import { findShellChild, shellChildren, shellRoute } from '../../app.routes.helpers';

describe('myntra routes', () => {
  it('protects Myntra list and detail routes with the auth guard', () => {
    expect(shellRoute().canActivate).toEqual([authGuard]);
    for (const path of ['marketplace/myntra', 'marketplace/myntra/:connectionId']) {
      const route = findShellChild(path);
      expect(route?.loadComponent).toBeTruthy();
    }
  });

  it('declares the static Myntra list route before the connection detail route', () => {
    const paths = shellChildren().map((entry) => entry.path);
    expect(paths.indexOf('marketplace/myntra')).toBeLessThan(
      paths.indexOf('marketplace/myntra/:connectionId'),
    );
  });
});
