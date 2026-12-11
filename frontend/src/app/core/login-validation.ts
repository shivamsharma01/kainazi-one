export function loginValidationError(email: string, password: string): string | null {
  if (!email.trim()) {
    return 'Email is required';
  }
  if (!email.includes('@')) {
    return 'Enter a valid email';
  }
  if (!password) {
    return 'Password is required';
  }
  return null;
}
