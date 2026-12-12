import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { isSafeHttpMethod } from './api-error';
import { AuthService } from './auth.service';

/**
 * Attaches the Bearer token and refreshes on genuine 401 responses.
 * Only idempotent methods are automatically replayed after refresh so POST/PUT/PATCH/DELETE
 * are never blindly retried.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const token = auth.token();
  const authorized =
    token && !req.url.startsWith('/api/auth/')
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req;

  return next(authorized).pipe(
    catchError((error: HttpErrorResponse) => {
      const isAuthRoute = req.url.startsWith('/api/auth/');
      const alreadyRetried = req.headers.has('X-Retry');
      if (error.status !== 401 || isAuthRoute || alreadyRetried) {
        return throwError(() => error);
      }

      return from(auth.refresh()).pipe(
        switchMap((ok) => {
          if (!ok || !auth.token()) {
            return throwError(() => error);
          }
          if (!isSafeHttpMethod(req.method)) {
            // Session restored for subsequent calls; do not replay non-idempotent work.
            return throwError(() => error);
          }
          return next(
            req.clone({
              setHeaders: {
                Authorization: `Bearer ${auth.token()}`,
                'X-Retry': '1',
              },
            }),
          );
        }),
      );
    }),
  );
};
