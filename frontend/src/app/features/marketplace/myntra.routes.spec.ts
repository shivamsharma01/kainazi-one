import { routes } from '../../app.routes';

describe('myntra routes', () => {
  it('protects Myntra list and detail routes with the auth guard', () => {
    for (const path of ['marketplace/myntra', 'marketplace/myntra/:connectionId']) {
      const route = routes.find((entry) => entry.path === path);
      expect(route?.canActivate?.length).toBeGreaterThan(0);
      expect(route?.loadComponent).toBeTruthy();
    }
  });

  it('declares the static Myntra list route before the connection detail route', () => {
    const paths = routes.map((entry) => entry.path);
    expect(paths.indexOf('marketplace/myntra')).toBeLessThan(paths.indexOf('marketplace/myntra/:connectionId'));
  });
});
