import { shellChildren } from '../../app.routes.helpers';

describe('shipping routes', () => {
  it('registers shipment and courier configuration routes', () => {
    const paths = shellChildren().map((route) => route.path);
    expect(paths).toContain('shipping');
    expect(paths).toContain('shipping/:id');
    expect(paths).toContain('shipping/couriers');
    expect(paths).toContain('shipping/couriers/new');
    expect(paths).toContain('shipping/couriers/:id/edit');
  });
});
