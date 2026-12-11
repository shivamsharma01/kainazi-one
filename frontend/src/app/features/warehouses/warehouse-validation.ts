import { WarehouseFormValue, WarehouseMappingFormValue } from './warehouse.models';

export function warehouseFormError(value: WarehouseFormValue): string | null {
  if (!value.name.trim()) {
    return 'Warehouse name is required';
  }
  if (value.name.trim().length > 160) {
    return 'Warehouse name must be 160 characters or fewer';
  }
  if (!value.code.trim()) {
    return 'Warehouse code is required';
  }
  if (value.code.trim().length > 80) {
    return 'Warehouse code must be 80 characters or fewer';
  }
  if (value.description.trim().length > 1000) {
    return 'Description must be 1000 characters or fewer';
  }
  if (!value.addressLine1.trim()) {
    return 'Address line 1 is required';
  }
  if (value.addressLine1.trim().length > 200) {
    return 'Address line 1 must be 200 characters or fewer';
  }
  if (value.addressLine2.trim().length > 200) {
    return 'Address line 2 must be 200 characters or fewer';
  }
  if (!value.city.trim()) {
    return 'City is required';
  }
  if (!value.state.trim()) {
    return 'State is required';
  }
  if (!value.postalCode.trim()) {
    return 'Postal code is required';
  }
  if (!value.country.trim()) {
    return 'Country is required';
  }
  if (value.contactPerson.trim().length > 120) {
    return 'Contact person must be 120 characters or fewer';
  }
  if (value.contactPhone.trim().length > 40) {
    return 'Contact phone must be 40 characters or fewer';
  }
  return null;
}

export function warehouseMappingFormError(value: WarehouseMappingFormValue): string | null {
  if (!value.channelConnectionId) {
    return 'Choose a channel connection';
  }
  if (!value.externalWarehouseId.trim()) {
    return 'External warehouse id is required';
  }
  if (value.externalWarehouseId.trim().length > 120) {
    return 'External warehouse id must be 120 characters or fewer';
  }
  if (value.externalWarehouseName.trim().length > 160) {
    return 'External warehouse name must be 160 characters or fewer';
  }
  return null;
}
