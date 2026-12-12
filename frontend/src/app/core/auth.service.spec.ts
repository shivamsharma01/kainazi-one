import { HttpClient, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService } from './auth.service';

describe('AuthService refresh coordination', () => {
  let auth: AuthService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), AuthService],
    });
    auth = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('shares one in-flight refresh across concurrent callers', async () => {
    const first = auth.refresh();
    const second = auth.refresh();

    const req = httpMock.expectOne('/api/auth/refresh');
    expect(req.request.withCredentials).toBe(true);
    req.flush({
      accessToken: 'access-1',
      tokenType: 'Bearer',
      expiresIn: 900,
      user: {
        userId: 'u1',
        email: 'a@b.test',
        displayName: 'A',
        role: 'OWNER',
        tenantId: 't1',
        tenantName: 'Co',
        tenantSlug: 'co',
      },
    });

    await expect(first).resolves.toBe(true);
    await expect(second).resolves.toBe(true);
    expect(auth.token()).toBe('access-1');
    httpMock.expectNone('/api/auth/refresh');
  });

  it('clears local auth state when refresh fails', async () => {
    const pending = auth.refresh();
    const req = httpMock.expectOne('/api/auth/refresh');
    req.flush({ error: 'unauthenticated', status: 401, code: 'UNAUTHENTICATED' }, { status: 401, statusText: 'Unauthorized' });
    await expect(pending).resolves.toBe(false);
    expect(auth.token()).toBeNull();
  });
});
