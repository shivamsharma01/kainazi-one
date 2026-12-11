import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelListPage } from './channel-list';
import { ChannelConnection, ChannelPage } from './channel.models';
import { ChannelService } from './channel.service';

const connection: ChannelConnection = {
  id: '11111111-1111-1111-1111-111111111111',
  tenantId: '22222222-2222-2222-2222-222222222222',
  channelType: 'MYNTRA',
  displayName: 'Myntra Account 1',
  externalAccountId: 'MYN-1',
  status: 'PENDING',
  authType: 'NONE',
  authStatus: 'NOT_CONFIGURED',
  credentialsConfigured: false,
  tokenExpiresAt: null,
  lastAuthAt: null,
  lastSyncAt: null,
  syncHealth: 'UNKNOWN',
  integrationVersion: null,
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

function pageOf(items: ChannelConnection[]): ChannelPage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('ChannelListPage', () => {
  async function render(options: {
    role: 'OWNER' | 'MEMBER';
    list: () => Promise<ChannelPage>;
    updateStatus?: ChannelService['updateStatus'];
  }) {
    await TestBed.configureTestingModule({
      imports: [ChannelListPage],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: options.role }),
            loadMe: async () => ({ role: options.role }),
            logout: async () => undefined,
          },
        },
        {
          provide: ChannelService,
          useValue: {
            list: options.list,
            updateStatus: options.updateStatus ?? (async () => connection),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ChannelListPage);
    fixture.detectChanges();
    return fixture;
  }

  it('shows a loading state before connections arrive', async () => {
    let resolveList: (page: ChannelPage) => void = () => undefined;
    const fixture = await render({
      role: 'OWNER',
      list: () =>
        new Promise<ChannelPage>((resolve) => {
          resolveList = resolve;
        }),
    });
    expect(fixture.nativeElement.textContent).toContain('Loading channel connections');
    resolveList(pageOf([]));
    await fixture.whenStable();
    fixture.detectChanges();
  });

  it('shows an empty state when there are no connections', async () => {
    const fixture = await render({ role: 'OWNER', list: async () => pageOf([]) });
    await fixture.whenStable();
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No channel connections yet.');
  });

  it('renders channel connections', async () => {
    const fixture = await render({ role: 'OWNER', list: async () => pageOf([connection]) });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Myntra Account 1');
    expect(fixture.nativeElement.textContent).toContain('MYNTRA');
    expect(fixture.nativeElement.textContent).toContain('Add connection');
  });

  it('hides owner actions from members', async () => {
    const fixture = await render({ role: 'MEMBER', list: async () => pageOf([connection]) });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Myntra Account 1');
    expect(fixture.nativeElement.textContent).not.toContain('Add connection');
    expect(fixture.nativeElement.textContent).not.toContain('Activate');
    expect(fixture.nativeElement.textContent).not.toContain('Deactivate');
  });

  it('activates and deactivates a connection', async () => {
    const updateStatus = vi.fn(async () => ({ ...connection, status: 'ACTIVE' as const }));
    const fixture = await render({
      role: 'OWNER',
      list: async () => pageOf([connection]),
      updateStatus,
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();

    await fixture.componentInstance.setStatus(connection, 'ACTIVE');
    expect(updateStatus).toHaveBeenCalledWith(connection.id, 'ACTIVE');
    expect(fixture.componentInstance.message()).toBe('Connection activated');

    await fixture.componentInstance.setStatus(connection, 'INACTIVE');
    expect(updateStatus).toHaveBeenCalledWith(connection.id, 'INACTIVE');
    expect(fixture.componentInstance.message()).toBe('Connection deactivated');
  });

  it('shows an error when listing fails', async () => {
    const fixture = await render({
      role: 'OWNER',
      list: async () => {
        throw new Error('network');
      },
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load channel connections');
  });
});
