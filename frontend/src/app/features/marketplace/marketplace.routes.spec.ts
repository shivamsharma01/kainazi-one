import { routes } from '../../app.routes';

describe('marketplace routes', () => {
  it('registers marketplace operations route', () => {
    expect(routes.map((route) => route.path)).toContain('marketplace');
  });
});
