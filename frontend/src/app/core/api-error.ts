import { HttpErrorResponse } from '@angular/common/http';

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ParsedApiError {
  status: number;
  message: string;
  code: string | null;
  fieldErrors: ApiFieldError[];
  requestId: string | null;
  /** True only for HTTP 401 authentication failures. */
  isUnauthenticated: boolean;
  isForbidden: boolean;
  isConflict: boolean;
  isPayloadTooLarge: boolean;
  isServerError: boolean;
}

interface ApiErrorBody {
  error?: unknown;
  message?: unknown;
  code?: unknown;
  status?: unknown;
  fieldErrors?: unknown;
  requestId?: unknown;
}

function asString(value: unknown): string | null {
  return typeof value === 'string' && value.trim().length > 0 ? value : null;
}

function parseFieldErrors(value: unknown): ApiFieldError[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const out: ApiFieldError[] = [];
  for (const item of value) {
    if (!item || typeof item !== 'object') {
      continue;
    }
    const field = asString((item as { field?: unknown }).field);
    const message = asString((item as { message?: unknown }).message);
    if (field && message) {
      out.push({ field, message });
    }
  }
  return out;
}

/** Maps a backend ApiError (or fallback body) into a stable client shape. Never surfaces stack traces. */
export function parseApiError(error: unknown, fallback = 'Request failed'): ParsedApiError {
  const http = error instanceof HttpErrorResponse ? error : null;
  const status = http?.status ?? 0;
  const body = (http?.error && typeof http.error === 'object' ? http.error : {}) as ApiErrorBody;

  let message = asString(body.error) ?? asString(body.message) ?? fallback;
  if (typeof http?.error === 'string' && http.error.trim()) {
    // Non-JSON error bodies can include HTML; keep a generic fallback.
    message = fallback;
  }
  if (message.toLowerCase().includes('exception') || message.toLowerCase().includes('stack')) {
    message = fallback;
  }

  return {
    status,
    message,
    code: asString(body.code),
    fieldErrors: parseFieldErrors(body.fieldErrors),
    requestId: asString(body.requestId),
    isUnauthenticated: status === 401,
    isForbidden: status === 403,
    isConflict: status === 409,
    isPayloadTooLarge: status === 413,
    isServerError: status >= 500,
  };
}

export function isSafeHttpMethod(method: string | undefined): boolean {
  const normalized = (method ?? 'GET').toUpperCase();
  return normalized === 'GET' || normalized === 'HEAD' || normalized === 'OPTIONS';
}
