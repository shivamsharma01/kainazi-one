import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { MarketplaceOpsPage } from './marketplace-ops';
import { MarketplaceService } from './marketplace.service';

describe('MarketplaceOpsPage', () => {
  it('lists adapters and sync history', async () => {
    await TestBed.configureTestingModule({
      imports: [MarketplaceOpsPage],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'OWNER' }),
            loadMe: async () => ({ role: 'OWNER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: MarketplaceService,
          useValue: {
            listAdapters: async () => [
              {
                marketplaceCode: 'MOCK',
                integrationVersion: 'mock-1',
                authenticationType: 'API_KEY',
                capabilities: ['FETCH_ORDERS'],
              },
            ],
            listSync: async () => ({
              items: [
                {
                  id: 's1',
                  channelConnectionId: 'c1',
                  marketplaceCode: 'MOCK',
                  operationType: 'ORDER_IMPORT',
                  direction: 'INBOUND',
                  status: 'SUCCEEDED',
                  correlationId: 'x',
                  idempotencyKey: 'y',
                  attemptCount: 1,
                  startedAt: null,
                  completedAt: null,
                  lastErrorCode: null,
                  lastErrorMessage: null,
                  resultSummary: 'Imported',
                  createdAt: '2026-01-01T00:00:00Z',
                  updatedAt: '2026-01-01T00:00:00Z',
                },
              ],
              page: 0,
              size: 20,
              totalItems: 1,
              totalPages: 1,
            }),
            listEvents: async () => ({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(MarketplaceOpsPage);
    await fixture.componentInstance.load();
    await fixture.whenStable();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('MOCK');
    expect(el.textContent).toContain('ORDER_IMPORT');
    expect(el.querySelector('nav a[href="/marketplace"]')).toBeTruthy();
    expect(el.querySelector('nav a[href="/marketplace/myntra"]')).toBeTruthy();
  });
});
