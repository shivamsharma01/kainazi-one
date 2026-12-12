import { authGuard } from '../../core/auth.guard';
import { findShellChild, shellChildren, shellRoute } from '../../app.routes.helpers';

describe('returns routes', () => {
  it('protects returns routes with the auth guard', () => {
    expect(shellRoute().canActivate).toEqual([authGuard]);
    for (const path of ['returns', 'returns/new', 'returns/rto', 'returns/:id']) {
      const route = findShellChild(path);
      expect(route, path).toBeTruthy();
      expect(route?.loadComponent).toBeTruthy();
    }
  });

  it('declares static returns routes before the :id route', () => {
    const paths = shellChildren().map((entry) => entry.path);
    expect(paths.indexOf('returns/new')).toBeLessThan(paths.indexOf('returns/:id'));
    expect(paths.indexOf('returns/rto')).toBeLessThan(paths.indexOf('returns/:id'));
  });

  it('lazy loads the returns pages', async () => {
    const loaders = ['returns', 'returns/new', 'returns/rto', 'returns/:id'].map(
      (path) => findShellChild(path)?.loadComponent,
    );
    for (const load of loaders) {
      expect(load).toBeTypeOf('function');
      expect(await (load as () => Promise<unknown>)()).toBeTruthy();
    }
  });
});
