import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { MyntraListPage } from './myntra-list';

describe('MyntraListPage', () => {
  it('lists only MYNTRA channel connections', async () => {
    await TestBed.configureTestingModule({
      imports: [MyntraListPage],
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
          provide: ChannelService,
          useValue: {
            list: async () => ({
              items: [
                {
                  id: 'm1',
                  tenantId: 't1',
                  channelType: 'MYNTRA',
                  displayName: 'Myntra staging',
                  externalAccountId: null,
                  status: 'ACTIVE',
                  authType: 'TOKEN',
                  authStatus: 'HEALTHY',
                  credentialsConfigured: true,
                  tokenExpiresAt: null,
                  lastAuthAt: null,
                  lastSyncAt: null,
                  syncHealth: 'HEALTHY',
                  integrationVersion: 'ppmp-v4',
                  createdAt: '2026-01-01T00:00:00Z',
                  updatedAt: '2026-01-01T00:00:00Z',
                },
                {
                  id: 'a1',
                  tenantId: 't1',
                  channelType: 'AMAZON',
                  displayName: 'Amazon',
                  externalAccountId: null,
                  status: 'PENDING',
                  authType: 'NONE',
                  authStatus: 'NOT_CONFIGURED',
                  credentialsConfigured: false,
                  tokenExpiresAt: null,
                  lastAuthAt: null,
                  lastSyncAt: null,
                  syncHealth: 'UNKNOWN',
                  integrationVersion: null,
                  createdAt: '2026-01-01T00:00:00Z',
                  updatedAt: '2026-01-01T00:00:00Z',
                },
              ],
              page: 0,
              size: 100,
              totalItems: 2,
              totalPages: 1,
            }),
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(MyntraListPage);
    await fixture.componentInstance.load();
    await fixture.whenStable();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('Myntra staging');
    expect(el.textContent).not.toContain('Amazon');
    expect(el.querySelector('nav a[href="/marketplace/myntra"]')).toBeTruthy();
  });
});
