import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { OrderOpsService } from '../orders/order-ops.service';
import { HomePage } from './home';

describe('HomePage', () => {
  async function setup(options?: { queuesFail?: boolean }) {
    const workQueues = options?.queuesFail
      ? vi.fn(async () => {
          throw new Error('down');
        })
      : vi.fn(async () => ({
          queues: [
            {
              key: 'open_exceptions',
              label: 'Open operational exceptions',
              count: 2,
              href: '/order-ops/exceptions?status=OPEN',
              nextAction: 'Investigate and resolve',
            },
          ],
        }));

    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({
              role: 'OWNER',
              tenantName: 'Acme',
              displayName: 'Owner',
              email: 'o@test',
            }),
            loadMe: async () => ({
              role: 'OWNER',
              tenantName: 'Acme',
              displayName: 'Owner',
              email: 'o@test',
            }),
            createMember: vi.fn(),
            logout: async () => undefined,
          },
        },
        { provide: OrderOpsService, useValue: { workQueues } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(HomePage);
    await fixture.componentInstance.ngOnInit();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, workQueues };
  }

  it('renders work queues with counts and next actions', async () => {
    const { fixture } = await setup();
    expect(fixture.nativeElement.textContent).toContain('Exceptions, returns, and marketplace');
    expect(fixture.nativeElement.textContent).toContain('Open operational exceptions');
    expect(fixture.nativeElement.textContent).toContain('2');
    expect(fixture.nativeElement.textContent).toContain('Investigate and resolve');
  });

  it('does not keep queues after a failed reload', async () => {
    const { fixture, workQueues } = await setup();
    workQueues.mockRejectedValueOnce(new Error('down'));
    await fixture.componentInstance.loadQueues();
    fixture.detectChanges();
    expect(fixture.componentInstance.queues()).toEqual([]);
    expect(fixture.nativeElement.textContent).toContain('Could not load work queues');
  });
});
