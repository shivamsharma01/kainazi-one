import { routes } from '../../app.routes';

describe('marketplace routes', () => {
  it('registers marketplace operations and Myntra routes', () => {
    const paths = routes.map((route) => route.path);
    expect(paths).toContain('marketplace');
    expect(paths).toContain('marketplace/myntra');
    expect(paths).toContain('marketplace/myntra/:connectionId');
  });
});
