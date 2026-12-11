import { loginValidationError } from './login-validation';

describe('loginValidationError', () => {
  it('requires an email and password', () => {
    expect(loginValidationError('', 'password1')).toBe('Email is required');
    expect(loginValidationError('owner', 'password1')).toBe('Enter a valid email');
    expect(loginValidationError('owner@example.com', '')).toBe('Password is required');
  });

  it('accepts a complete login form', () => {
    expect(loginValidationError('owner@example.com', 'password1')).toBeNull();
  });
});
