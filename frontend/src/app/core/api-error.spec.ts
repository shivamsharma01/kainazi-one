import { HttpErrorResponse } from '@angular/common/http';
import { isSafeHttpMethod, parseApiError } from './api-error';

describe('parseApiError', () => {
  it('parses the backend error contract', () => {
    const parsed = parseApiError(
      new HttpErrorResponse({
        status: 409,
        error: {
          error: 'Already exists',
          status: 409,
          code: 'CONFLICT',
          fieldErrors: [{ field: 'email', message: 'taken' }],
          requestId: 'req-1',
        },
      }),
    );

    expect(parsed.status).toBe(409);
    expect(parsed.message).toBe('Already exists');
    expect(parsed.code).toBe('CONFLICT');
    expect(parsed.isConflict).toBe(true);
    expect(parsed.isUnauthenticated).toBe(false);
    expect(parsed.fieldErrors).toEqual([{ field: 'email', message: 'taken' }]);
    expect(parsed.requestId).toBe('req-1');
  });

  it('marks 413 as payload too large and 500 as server error without treating them as auth failures', () => {
    const oversized = parseApiError(
      new HttpErrorResponse({
        status: 413,
        error: { error: 'Upload exceeds the configured size limit', code: 'PAYLOAD_TOO_LARGE', status: 413 },
      }),
    );
    expect(oversized.isPayloadTooLarge).toBe(true);
    expect(oversized.isUnauthenticated).toBe(false);

    const server = parseApiError(
      new HttpErrorResponse({
        status: 500,
        error: { error: 'An unexpected error occurred', code: 'INTERNAL_ERROR', status: 500 },
      }),
    );
    expect(server.isServerError).toBe(true);
    expect(server.isUnauthenticated).toBe(false);
  });

  it('does not surface stack-like messages', () => {
    const parsed = parseApiError(
      new HttpErrorResponse({
        status: 500,
        error: { error: 'java.lang.IllegalStateException: boom' },
      }),
      'Safe fallback',
    );
    expect(parsed.message).toBe('Safe fallback');
  });
});

describe('isSafeHttpMethod', () => {
  it('allows only idempotent methods for automatic replay', () => {
    expect(isSafeHttpMethod('GET')).toBe(true);
    expect(isSafeHttpMethod('HEAD')).toBe(true);
    expect(isSafeHttpMethod('OPTIONS')).toBe(true);
    expect(isSafeHttpMethod('POST')).toBe(false);
    expect(isSafeHttpMethod('PUT')).toBe(false);
    expect(isSafeHttpMethod('PATCH')).toBe(false);
    expect(isSafeHttpMethod('DELETE')).toBe(false);
  });
});
