import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { TagLoopService } from './tag-loop.service';

describe('TagLoopService', () => {
  let service: TagLoopService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), TagLoopService],
    });
    service = TestBed.inject(TagLoopService);
    http = TestBed.inject(HttpTestingController);
  });

  it('posts multipart source import', async () => {
    const promise = service.importSource('c1', 'j1', new File(['a'], 'pack.xlsx'));
    const req = http.expectOne('/api/marketplace/myntra/connections/c1/tag-loops/jobs/j1/source');
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBe(true);
    req.flush({ id: 'j1', status: 'SOURCE_LOADED', rows: [], audit: [], continuityWarnings: [] });
    await expect(promise).resolves.toMatchObject({ id: 'j1' });
  });

  it('downloads generated workbook as blob', async () => {
    const promise = service.download('c1', 'j1');
    const req = http.expectOne('/api/marketplace/myntra/connections/c1/tag-loops/jobs/j1/download');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['xlsx']));
    const blob = await promise;
    expect(blob.size).toBeGreaterThan(0);
  });
});
