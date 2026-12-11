import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth.service';
import { ChannelFormPage } from './channel-form';
import { ChannelService } from './channel.service';

describe('ChannelFormPage', () => {
  const create = vi.fn();

  beforeEach(() => {
    create.mockReset();
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [ChannelFormPage],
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
          useValue: { create, get: async () => undefined, update: async () => undefined },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ChannelFormPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    return fixture;
  }

  it('shows client validation before creating a connection', async () => {
    const fixture = await render();
    await fixture.componentInstance.submit();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Choose a channel type');
    expect(create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Choose a channel type');
  });

  it('creates a connection and opens its details', async () => {
    create.mockResolvedValue({ id: '33333333-3333-3333-3333-333333333333' });
    const fixture = await render();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.componentInstance.channelType = 'MYNTRA';
    fixture.componentInstance.displayName = 'Myntra Account 1';
    fixture.componentInstance.externalAccountId = 'MYN-1';
    await fixture.componentInstance.submit();
    expect(create).toHaveBeenCalledWith({
      channelType: 'MYNTRA',
      displayName: 'Myntra Account 1',
      externalAccountId: 'MYN-1',
    });
    expect(navigate).toHaveBeenCalled();
  });

  it('shows the API error when creation fails', async () => {
    create.mockRejectedValue(new HttpErrorResponse({ status: 409, error: { error: 'That marketplace account is already connected' } }));
    const fixture = await render();
    fixture.componentInstance.channelType = 'MYNTRA';
    fixture.componentInstance.displayName = 'Myntra Account 1';
    await fixture.componentInstance.submit();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('That marketplace account is already connected');
    expect(fixture.nativeElement.textContent).toContain('That marketplace account is already connected');
  });
});
