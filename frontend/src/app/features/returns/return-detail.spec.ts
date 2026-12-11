import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ReturnDetailPage, defaultInspectRow, restockPreview, validateInspection } from './return-detail';
import { ReturnDetail, ReturnItem, ReturnStatus } from './returns.models';
import { ReturnsService } from './returns.service';

function item(overrides: Partial<ReturnItem> = {}): ReturnItem {
  return {
    id: 'ri1',
    orderItemId: 'oi1',
    skuId: 's1',
    warehouseId: 'w1',
    receivingWarehouseId: 'w2',
    requestedQuantity: 3,
    receivedQuantity: 3,
    acceptedQuantity: 0,
    rejectedQuantity: 0,
    restockedQuantity: 0,
    reason: 'Too small',
    inspectionNotes: null,
    disposition: null,
    createdAt: '',
    updatedAt: '',
    ...overrides,
  };
}

function detailWith(status: ReturnStatus, items: ReturnItem[] = [item()]): ReturnDetail {
  return {
    id: 'r1',
    tenantId: 't1',
    orderId: 'o1',
    orderNumber: 'ORD-1',
    returnNumber: 'RET-1',
    returnType: 'CUSTOMER_RETURN',
    status,
    reason: 'Too small',
    notes: null,
    fulfillmentId: null,
    shipmentId: null,
    items,
    inventoryMovements: [
      {
        id: 'm1',
        tenantId: 't1',
        skuId: 's1',
        sellerSkuCode: 'SKU-1',
        warehouseId: 'w2',
        warehouseCode: 'WH-2',
        balanceId: 'b1',
        movementType: 'CUSTOMER_RETURN',
        quantity: 2,
        onHandBefore: 5,
        onHandAfter: 7,
        reservedBefore: 0,
        reservedAfter: 0,
        reason: 'Return restock RET-1',
        referenceId: 'r1',
        performedByUserId: 'u1',
        createdAt: '',
      },
    ],
    createdAt: '',
    updatedAt: '',
    receivedAt: null,
    completedAt: null,
  };
}

describe('inspection helpers', () => {
  it('builds a default row that restocks everything received', () => {
    const row = defaultInspectRow(item());
    expect(row).toMatchObject({ accepted: '3', rejected: '0', disposition: 'RESTOCK', restock: '3', warehouseId: 'w2' });
  });

  it('previews restock quantity and warehouse', () => {
    const row = { ...defaultInspectRow(item()), accepted: '3', restock: '2' };
    const preview = restockPreview(item(), row);
    expect(preview.restockQuantity).toBe(2);
    expect(preview.notRestockedQuantity).toBe(1);
    expect(preview.summary).toContain('Restock 2 unit(s) to warehouse w2');
  });

  it('previews no stock for non-restock dispositions', () => {
    const row = { ...defaultInspectRow(item()), disposition: 'DAMAGED' as const, restock: '3' };
    const preview = restockPreview(item(), row);
    expect(preview.restockQuantity).toBe(0);
    expect(preview.summary).toContain('No stock will be added');
  });

  it('validates quantity rules', () => {
    const base = defaultInspectRow(item());
    const run = (patch: Partial<typeof base>) => validateInspection([item()], { ri1: { ...base, ...patch } });
    expect(run({}).error).toBeNull();
    expect(run({ accepted: '3', rejected: '1' }).error).toContain('cannot exceed received');
    expect(run({ accepted: '2', restock: '3' }).error).toContain('restock quantity cannot exceed accepted');
    expect(run({ disposition: 'DISPOSE', restock: '1' }).error).toContain('only the RESTOCK');
    expect(run({ accepted: 'abc' }).error).toContain('whole numbers');
    expect(run({ restock: '' }).error).toContain('whole numbers');
  });

  it('skips already restocked items', () => {
    const restocked = item({ restockedQuantity: 2, acceptedQuantity: 2, disposition: 'RESTOCK' });
    const result = validateInspection([restocked], { ri1: defaultInspectRow(restocked) });
    expect(result.error).toContain('no items left');
  });
});

describe('ReturnDetailPage', () => {
  const svc = {
    get: vi.fn(),
    history: vi.fn(),
    approve: vi.fn(),
    markInTransit: vi.fn(),
    reject: vi.fn(),
    cancel: vi.fn(),
    receive: vi.fn(),
    inspect: vi.fn(),
    complete: vi.fn(),
  };
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    Object.values(svc).forEach((fn) => fn.mockReset());
    confirmSpy.mockReset();
    confirmSpy.mockReturnValue(true);
    svc.history.mockResolvedValue([
      { id: 'h1', previousStatus: null, newStatus: 'REQUESTED', reason: 'Created', performedByUserId: 'u1', createdAt: '' },
    ]);
  });

  async function render(status: ReturnStatus, items?: ReturnItem[]) {
    svc.get.mockResolvedValue(detailWith(status, items));
    await TestBed.configureTestingModule({
      imports: [ReturnDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => 'r1' } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        { provide: ReturnsService, useValue: svc },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ReturnDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  const buttons = (fixture: { nativeElement: HTMLElement }) =>
    Array.from(fixture.nativeElement.querySelectorAll('button')).map((b) => b.textContent?.trim());

  it('renders return, items, movements and history', async () => {
    const fixture = await render('RECEIVED');
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('RET-1');
    expect(text).toContain('SKU-1');
    expect(text).toContain('5 → 7');
    expect(text).toContain('Created');
  });

  it('offers actions matching each status', async () => {
    const requested = await render('REQUESTED');
    expect(buttons(requested)).toEqual(expect.arrayContaining(['Approve', 'Reject', 'Cancel return']));
    expect(buttons(requested)).not.toContain('Receive');
    TestBed.resetTestingModule();

    const approved = await render('APPROVED');
    expect(buttons(approved)).toEqual(expect.arrayContaining(['Mark in transit', 'Cancel return']));
    TestBed.resetTestingModule();

    const inTransit = await render('IN_TRANSIT');
    expect(buttons(inTransit)).toEqual(expect.arrayContaining(['Receive', 'Cancel return']));
    TestBed.resetTestingModule();

    const inspecting = await render('INSPECTING');
    expect(buttons(inspecting)).toEqual(expect.arrayContaining(['Save inspection', 'Complete return']));
    TestBed.resetTestingModule();

    const completed = await render('COMPLETED');
    expect(buttons(completed)).not.toContain('Approve');
    expect(buttons(completed)).not.toContain('Cancel return');
    expect(buttons(completed)).not.toContain('Complete return');
  });

  it('approves and reloads', async () => {
    svc.approve.mockResolvedValue(detailWith('APPROVED'));
    const fixture = await render('REQUESTED');
    const loadsBefore = svc.get.mock.calls.length;
    await fixture.componentInstance.approve();
    expect(svc.approve).toHaveBeenCalledWith('r1', undefined);
    expect(svc.get).toHaveBeenCalledTimes(loadsBefore + 1);
    expect(fixture.componentInstance.message()).toBe('Return approved');
  });

  it('marks in transit', async () => {
    svc.markInTransit.mockResolvedValue(detailWith('IN_TRANSIT'));
    const fixture = await render('APPROVED');
    await fixture.componentInstance.markInTransit();
    expect(svc.markInTransit).toHaveBeenCalledWith('r1', undefined);
  });

  it('requires a reason to reject or cancel', async () => {
    const fixture = await render('REQUESTED');
    await fixture.componentInstance.reject();
    expect(fixture.componentInstance.error()).toContain('reason is required');
    await fixture.componentInstance.cancel();
    expect(svc.reject).not.toHaveBeenCalled();
    expect(svc.cancel).not.toHaveBeenCalled();

    fixture.componentInstance.actionReason = ' Not eligible ';
    svc.reject.mockResolvedValue(detailWith('REJECTED'));
    await fixture.componentInstance.reject();
    expect(svc.reject).toHaveBeenCalledWith('r1', 'Not eligible');

    fixture.componentInstance.actionReason = 'Customer withdrew';
    svc.cancel.mockResolvedValue(detailWith('CANCELLED'));
    await fixture.componentInstance.cancel();
    expect(svc.cancel).toHaveBeenCalledWith('r1', 'Customer withdrew');
  });

  it('does not cancel when confirmation is declined', async () => {
    confirmSpy.mockReturnValue(false);
    const fixture = await render('APPROVED');
    fixture.componentInstance.actionReason = 'x';
    await fixture.componentInstance.cancel();
    expect(svc.cancel).not.toHaveBeenCalled();
  });

  it('receives with warehouse and per-item quantities', async () => {
    svc.receive.mockResolvedValue(detailWith('RECEIVED'));
    const fixture = await render('IN_TRANSIT');
    const page = fixture.componentInstance;
    page.receiveWarehouseId = ' w2 ';
    page.receiveQuantities['ri1'] = '2';
    await page.receive();
    expect(svc.receive).toHaveBeenCalledWith('r1', {
      receivingWarehouseId: 'w2',
      items: [{ returnItemId: 'ri1', receivedQuantity: 2 }],
    });
  });

  it('validates receive input', async () => {
    const fixture = await render('IN_TRANSIT');
    const page = fixture.componentInstance;
    page.receiveWarehouseId = '';
    await page.receive();
    expect(page.error()).toContain('warehouse');
    page.receiveWarehouseId = 'w2';
    page.receiveQuantities['ri1'] = '9';
    await page.receive();
    expect(page.error()).toContain('between 0 and 3');
    expect(svc.receive).not.toHaveBeenCalled();
  });

  it('updates the restock preview as inspection values change', async () => {
    const fixture = await render('RECEIVED');
    const page = fixture.componentInstance;
    const el: HTMLElement = fixture.nativeElement;
    const preview = () => el.querySelector('[data-testid="restock-preview"]')!.textContent;
    const setField = async (selector: string, value: string, eventName: string) => {
      const control = el.querySelector(selector) as HTMLInputElement | HTMLSelectElement;
      control.value = value;
      control.dispatchEvent(new Event(eventName, { bubbles: true }));
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();
    };

    expect(preview()).toContain('Restock 3 unit(s) to warehouse w2');
    expect(page.totalRestockPreview()).toBe(3);

    const numbers = el.querySelectorAll('input[type="number"]');
    expect(numbers.length).toBe(3);
    await setField('input[type="number"]:nth-of-type(1)', '2', 'input');
    expect(page.inspectRows['ri1'].accepted).toBe(2);
    const inputs = Array.from(numbers) as HTMLInputElement[];
    for (const [index, value] of [[1, '1'], [2, '1']] as const) {
      inputs[index].value = value;
      inputs[index].dispatchEvent(new Event('input', { bubbles: true }));
    }
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(preview()).toContain('Restock 1 unit(s)');
    expect(preview()).toContain('1 accepted unit(s) will not be added');
    expect(page.totalRestockPreview()).toBe(1);

    await setField('select', 'DAMAGED', 'change');
    expect(page.inspectRows['ri1'].disposition).toBe('DAMAGED');
    expect(preview()).toContain('No stock will be added (DAMAGED)');
    expect(page.totalRestockPreview()).toBe(0);
    expect(el.textContent).toContain('Total restock preview: 0 unit(s)');
  });

  it('submits inspection payload', async () => {
    svc.inspect.mockResolvedValue(detailWith('INSPECTING'));
    const fixture = await render('RECEIVED');
    const page = fixture.componentInstance;
    page.inspectRows['ri1'].accepted = '2';
    page.inspectRows['ri1'].rejected = '1';
    page.inspectRows['ri1'].restock = '2';
    page.inspectRows['ri1'].notes = 'One torn';
    await page.inspect();
    expect(svc.inspect).toHaveBeenCalledWith('r1', {
      items: [
        {
          returnItemId: 'ri1',
          acceptedQuantity: 2,
          rejectedQuantity: 1,
          disposition: 'RESTOCK',
          restockQuantity: 2,
          inspectionNotes: 'One torn',
          receivingWarehouseId: 'w2',
        },
      ],
    });
  });

  it('blocks invalid inspection before calling the API', async () => {
    const fixture = await render('RECEIVED');
    const page = fixture.componentInstance;
    page.inspectRows['ri1'].accepted = '2';
    page.inspectRows['ri1'].restock = '3';
    await page.inspect();
    expect(page.error()).toContain('restock quantity cannot exceed accepted');
    expect(svc.inspect).not.toHaveBeenCalled();
  });

  it('locks inspection for restocked items', async () => {
    const restocked = item({ restockedQuantity: 2, acceptedQuantity: 2, disposition: 'RESTOCK' });
    const fixture = await render('INSPECTING', [restocked]);
    expect(fixture.nativeElement.textContent).toContain('inspection is locked');
    expect(fixture.nativeElement.querySelectorAll('input[type="number"]').length).toBe(0);
  });

  it('completes the return after confirmation', async () => {
    svc.complete.mockResolvedValue(detailWith('COMPLETED'));
    const fixture = await render('INSPECTING');
    await fixture.componentInstance.complete();
    expect(confirmSpy).toHaveBeenCalled();
    expect(svc.complete).toHaveBeenCalledWith('r1', undefined);
  });

  it('shows API errors from actions', async () => {
    svc.approve.mockRejectedValue(
      new HttpErrorResponse({ error: { error: 'Cannot transition return from APPROVED to APPROVED' }, status: 409 }),
    );
    const fixture = await render('REQUESTED');
    await fixture.componentInstance.approve();
    expect(fixture.componentInstance.error()).toBe('Cannot transition return from APPROVED to APPROVED');
  });

  it('shows an error when the return cannot be loaded', async () => {
    svc.get.mockRejectedValue(new Error('404'));
    await TestBed.configureTestingModule({
      imports: [ReturnDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => 'r1' } } } },
        {
          provide: AuthService,
          useValue: { user: () => ({ role: 'MEMBER' }), loadMe: async () => ({}), logout: async () => undefined },
        },
        { provide: ReturnsService, useValue: svc },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ReturnDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load return');
  });
});
