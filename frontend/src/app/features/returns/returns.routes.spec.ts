import { authGuard } from '../../core/auth.guard';
import { routes } from '../../app.routes';

describe('returns routes', () => {
  it('protects returns routes with the auth guard', () => {
    for (const path of ['returns', 'returns/new', 'returns/rto', 'returns/:id']) {
      const route = routes.find((entry) => entry.path === path);
      expect(route, path).toBeTruthy();
      expect(route?.canActivate).toEqual([authGuard]);
    }
  });

  it('declares static returns routes before the :id route', () => {
    const paths = routes.map((entry) => entry.path);
    expect(paths.indexOf('returns/new')).toBeLessThan(paths.indexOf('returns/:id'));
    expect(paths.indexOf('returns/rto')).toBeLessThan(paths.indexOf('returns/:id'));
  });

  it('lazy loads the returns pages', async () => {
    const loaders = ['returns', 'returns/new', 'returns/rto', 'returns/:id'].map((path) =>
      routes.find((entry) => entry.path === path)?.loadComponent,
    );
    for (const load of loaders) {
      expect(load).toBeTypeOf('function');
      expect(await (load as () => Promise<unknown>)()).toBeTruthy();
    }
  });
});
