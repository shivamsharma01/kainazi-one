import { warehouseFormError, warehouseMappingFormError } from './warehouse-validation';

const validWarehouse = {
  name: 'Delhi Main',
  code: 'DEL-MAIN',
  description: '',
  addressLine1: '12 Industrial Road',
  addressLine2: '',
  city: 'New Delhi',
  state: 'Delhi',
  postalCode: '110001',
  country: 'India',
  contactPerson: '',
  contactPhone: '',
};

describe('warehouse validation', () => {
  it('requires warehouse name and code', () => {
    expect(warehouseFormError({ ...validWarehouse, name: ' ' })).toBe('Warehouse name is required');
    expect(warehouseFormError({ ...validWarehouse, code: '' })).toBe('Warehouse code is required');
    expect(warehouseFormError(validWarehouse)).toBeNull();
  });

  it('requires address fields', () => {
    expect(warehouseFormError({ ...validWarehouse, addressLine1: '' })).toBe('Address line 1 is required');
    expect(warehouseFormError({ ...validWarehouse, city: '' })).toBe('City is required');
  });

  it('requires a channel connection and external warehouse id', () => {
    expect(
      warehouseMappingFormError({ channelConnectionId: '', externalWarehouseId: 'MN-1', externalWarehouseName: '' }),
    ).toBe('Choose a channel connection');
    expect(
      warehouseMappingFormError({
        channelConnectionId: '11111111-1111-1111-1111-111111111111',
        externalWarehouseId: '',
        externalWarehouseName: '',
      }),
    ).toBe('External warehouse id is required');
  });
});
