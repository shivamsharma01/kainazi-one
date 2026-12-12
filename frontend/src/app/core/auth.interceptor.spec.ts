import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let currentToken: string | null;
  let refresh: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    currentToken = 'old-token';
    refresh = vi.fn(async () => {
      currentToken = 'new-token';
      return true;
    });

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            token: () => currentToken,
            refresh,
          },
        },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('refreshes and retries GET on 401', async () => {
    const pending = firstValueFrom(http.get('/api/me'));

    const first = httpMock.expectOne('/api/me');
    expect(first.request.headers.get('Authorization')).toBe('Bearer old-token');
    first.flush(
      { error: 'Authentication required', status: 401, code: 'UNAUTHENTICATED' },
      { status: 401, statusText: 'Unauthorized' },
    );

    await Promise.resolve();
    const retry = httpMock.expectOne('/api/me');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new-token');
    expect(retry.request.headers.get('X-Retry')).toBe('1');
    retry.flush({ email: 'a@b.test' });

    await expect(pending).resolves.toEqual({ email: 'a@b.test' });
    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it('does not treat 403 as an expired session', async () => {
    const pending = firstValueFrom(http.get('/api/users')).catch((err) => err);
    const req = httpMock.expectOne('/api/users');
    req.flush({ error: 'Access denied', status: 403, code: 'FORBIDDEN' }, { status: 403, statusText: 'Forbidden' });

    const err = await pending;
    expect(err).toBeInstanceOf(HttpErrorResponse);
    expect((err as HttpErrorResponse).status).toBe(403);
    expect(refresh).not.toHaveBeenCalled();
  });

  it('does not refresh on 409, 413, or 500', async () => {
    for (const status of [409, 413, 500]) {
      const pending = firstValueFrom(http.get('/api/thing')).catch((err) => err);
      const req = httpMock.expectOne('/api/thing');
      req.flush({ error: 'x', status, code: 'X' }, { status, statusText: 'Err' });
      const err = await pending;
      expect((err as HttpErrorResponse).status).toBe(status);
    }
    expect(refresh).not.toHaveBeenCalled();
  });

  it('does not blindly replay non-idempotent POST after refresh', async () => {
    const pending = firstValueFrom(http.post('/api/orders', { a: 1 })).catch((err) => err);
    const first = httpMock.expectOne('/api/orders');
    first.flush({ error: 'Authentication required', status: 401 }, { status: 401, statusText: 'Unauthorized' });

    const err = await pending;
    expect(err).toBeInstanceOf(HttpErrorResponse);
    expect((err as HttpErrorResponse).status).toBe(401);
    expect(refresh).toHaveBeenCalledTimes(1);
    httpMock.expectNone('/api/orders');
  });
});
