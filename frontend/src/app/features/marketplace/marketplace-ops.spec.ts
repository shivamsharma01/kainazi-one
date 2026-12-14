import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { MarketplaceOpsPage } from './marketplace-ops';
import { MarketplaceService } from './marketplace.service';

describe('MarketplaceOpsPage', () => {
  const listAdapters = vi.fn();
  const listSync = vi.fn();
  const listEvents = vi.fn();

  beforeEach(() => {
    listAdapters.mockReset();
    listSync.mockReset();
    listEvents.mockReset();
    listAdapters.mockResolvedValue([
      {
        marketplaceCode: 'MOCK',
        integrationVersion: 'mock-1',
        authenticationType: 'API_KEY',
        capabilities: ['FETCH_ORDERS'],
      },
    ]);
    listSync.mockResolvedValue({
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
      totalItems: 25,
      totalPages: 2,
    });
    listEvents.mockResolvedValue({
      items: [
        {
          id: 'e1',
          channelConnectionId: 'c1',
          marketplaceCode: 'MOCK',
          eventType: 'ORDER_CREATED',
          externalEventId: 'ext-1',
          externalResourceId: null,
          receivedAt: '2026-01-01T00:00:00Z',
          processingStatus: 'PROCESSED',
          processingError: null,
          syncOperationId: null,
          processedAt: null,
          createdAt: '2026-01-01T00:00:00Z',
          replayEligible: false,
        },
      ],
      page: 0,
      size: 20,
      totalItems: 25,
      totalPages: 2,
    });
  });

  async function render() {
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
          useValue: { listAdapters, listSync, listEvents, replayEvent: vi.fn() },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(MarketplaceOpsPage);
    fixture.detectChanges();
    await fixture.componentInstance.load();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('lists adapters and sync history with pagination controls', async () => {
    const fixture = await render();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('MOCK');
    expect(el.textContent).toContain('ORDER_IMPORT');
    expect(el.textContent).toContain('Page 1 of 2');
    expect(el.textContent).toContain('Next');
  });

  it('loads the next sync page without inventing client-side slicing', async () => {
    const fixture = await render();
    listSync.mockResolvedValueOnce({
      items: [
        {
          id: 's2',
          channelConnectionId: 'c1',
          marketplaceCode: 'MOCK',
          operationType: 'INVENTORY_PUSH',
          direction: 'OUTBOUND',
          status: 'SUCCEEDED',
          correlationId: 'x2',
          idempotencyKey: 'y2',
          attemptCount: 1,
          startedAt: null,
          completedAt: null,
          lastErrorCode: null,
          lastErrorMessage: null,
          resultSummary: 'Pushed',
          createdAt: '2026-01-02T00:00:00Z',
          updatedAt: '2026-01-02T00:00:00Z',
        },
      ],
      page: 1,
      size: 20,
      totalItems: 25,
      totalPages: 2,
    });
    await fixture.componentInstance.loadSyncPage(1);
    fixture.detectChanges();
    expect(listSync).toHaveBeenCalledWith(undefined, 1, 20);
    expect(fixture.nativeElement.textContent).toContain('INVENTORY_PUSH');
  });

  it('resets both pages when the connection filter changes', async () => {
    const fixture = await render();
    listSync.mockClear();
    listEvents.mockClear();
    fixture.componentInstance.channelConnectionId = 'c9';
    await fixture.componentInstance.applyFilter();
    expect(listSync).toHaveBeenCalledWith('c9', 0, 20);
    expect(listEvents).toHaveBeenCalledWith('c9', 0, 20);
  });

  it('clears stale rows after a failed reload', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('ORDER_IMPORT');
    listSync.mockRejectedValueOnce(new Error('network'));
    listEvents.mockRejectedValueOnce(new Error('network'));
    listAdapters.mockRejectedValueOnce(new Error('network'));
    await fixture.componentInstance.load(0, 0);
    fixture.detectChanges();
    expect(fixture.componentInstance.syncPage()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('ORDER_IMPORT');
    expect(fixture.nativeElement.textContent).toContain('Could not load marketplace operations');
  });

  it('shows empty filter states', async () => {
    listSync.mockResolvedValue({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 });
    listEvents.mockResolvedValue({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 });
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('No sync operations for this filter.');
    expect(fixture.nativeElement.textContent).toContain('No inbound events for this filter.');
  });
});
