import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TagLoopJob } from './tag-loop.models';
import { TagLoopService } from './tag-loop.service';
import { TagLoopWorkflowPage } from './tag-loop-workflow';

const hugePackLog = '9007199254740993';

const job: TagLoopJob = {
  id: 'job-1',
  channelConnectionId: 'conn-1',
  status: 'RECONCILED',
  sourceFilename: 'pack.xlsx',
  sourceChecksum: 'abc',
  sourceByteSize: 10,
  templateId: 'tpl-1',
  templateChecksum: 'def',
  templateHeaderFingerprint: 'packlogid|skucode|tagloop',
  startTagLoop: null,
  sequenceRule: 'SELLER_CONFIRMED_CONSECUTIVE',
  generatedChecksum: null,
  generatedByteSize: null,
  reuploadChecksum: null,
  reuploadMatch: null,
  sourceRowCount: 2,
  eligibleRowCount: 2,
  rejectedRowCount: 0,
  warningCount: 0,
  continuityWarnings: [],
  rows: [
    {
      id: 'r1',
      sourceRowNumber: 2,
      packLogId: hugePackLog,
      skuCode: 'SKU-A',
      proposedTagLoop: null,
      assignedTagLoop: null,
      rowStatus: 'ELIGIBLE',
      issueCode: null,
      issueMessage: null,
      sellerEdited: false,
    },
    {
      id: 'r2',
      sourceRowNumber: 3,
      packLogId: '00123',
      skuCode: 'SKU-B',
      proposedTagLoop: null,
      assignedTagLoop: null,
      rowStatus: 'ELIGIBLE',
      issueCode: null,
      issueMessage: null,
      sellerEdited: false,
    },
  ],
  audit: [],
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  completedAt: null,
};

describe('TagLoopWorkflowPage', () => {
  let fixture: ComponentFixture<TagLoopWorkflowPage>;
  let page: TagLoopWorkflowPage;
  let current: TagLoopJob = structuredClone(job);
  const api = {
    listJobs: vi.fn(async () => [{ ...current, rows: [], audit: [], continuityWarnings: [] }]),
    listTemplates: vi.fn(async () => []),
    createJob: vi.fn(async () => {
      current = {
        ...structuredClone(job),
        id: 'job-new',
        status: 'CREATED',
        rows: [],
        audit: [],
        continuityWarnings: [],
      };
      return current;
    }),
    getJob: vi.fn(async () => structuredClone(current)),
    importSource: vi.fn(async () => {
      current = { ...current, status: 'SOURCE_LOADED' };
      return current;
    }),
    uploadTemplate: vi.fn(async () => {
      current = { ...current, status: 'RECONCILED' };
      return current;
    }),
    assign: vi.fn(async (_c: string, _j: string, start: string, overrides: { rowId: string; tagLoop: string }[]) => {
      const overrideMap = new Map(overrides.map((o) => [o.rowId, o.tagLoop]));
      current = {
        ...current,
        status: 'ASSIGNED',
        startTagLoop: start,
        generatedChecksum: null,
        generatedByteSize: null,
        reuploadMatch: null,
        reuploadChecksum: null,
        rows: current.rows.map((row, index) => {
          const proposed = `${start}${index === 0 ? '' : index}`;
          // simplistic propose for tests
          const proposedValue = index === 0 ? start : `MP${String(Number(start.replace(/\D/g, '') || 0) + index).padStart(5, '0')}`;
          const assigned = overrideMap.get(row.id) ?? proposedValue;
          const edited = overrideMap.has(row.id) && overrideMap.get(row.id) !== proposedValue;
          return {
            ...row,
            proposedTagLoop: proposedValue,
            assignedTagLoop: assigned,
            sellerEdited: edited,
            rowStatus: 'ASSIGNED' as const,
          };
        }),
      };
      return structuredClone(current);
    }),
    generate: vi.fn(async () => {
      current = { ...current, status: 'GENERATED', generatedChecksum: 'zzz', reuploadMatch: null };
      return structuredClone(current);
    }),
    download: vi.fn(async () => new Blob(['x'])),
    reupload: vi.fn(async () => {
      current = {
        ...current,
        status: 'REUPLOAD_VALIDATED',
        reuploadMatch: true,
        reuploadChecksum: 're-ok',
      };
      return structuredClone(current);
    }),
    complete: vi.fn(async () => {
      current = { ...current, status: 'COMPLETED', completedAt: '2026-01-02T00:00:00Z' };
      return structuredClone(current);
    }),
    selectTemplate: vi.fn(),
  };

  beforeEach(async () => {
    current = structuredClone(job);
    vi.clearAllMocks();
    await TestBed.configureTestingModule({
      imports: [TagLoopWorkflowPage],
      providers: [
        provideHttpClient(),
        provideRouter([]),
        { provide: TagLoopService, useValue: api },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => 'conn-1' } } },
        },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(TagLoopWorkflowPage);
    page = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('loads jobs and starts a new workflow', async () => {
    expect(api.listJobs).toHaveBeenCalledWith('conn-1');
    await page.startNewJob();
    expect(api.createJob).toHaveBeenCalled();
    expect(page.job()?.status).toBe('CREATED');
  });

  it('assigns a sequence and shows preview step', async () => {
    page.job.set(structuredClone(job));
    page.startTagLoop = 'MP00010';
    await page.assign();
    expect(api.assign).toHaveBeenCalled();
    expect(page.step()).toBe(5);
    expect(page.job()?.rows[0].assignedTagLoop).toBe('MP00010');
  });

  it('persists row edits before generate so workbook matches the UI', async () => {
    page.job.set(structuredClone(job));
    page.startTagLoop = 'MP00010';
    await page.assign();
    page.setRowEdit(page.job()!.rows[0], 'MP77777');
    expect(page.hasUnsavedAssignmentChanges()).toBe(true);
    await page.generate();
    expect(api.assign).toHaveBeenCalledTimes(2);
    const lastAssign = api.assign.mock.calls.at(-1)!;
    expect(lastAssign[2]).toBe('MP00010');
    expect(lastAssign[3]).toEqual([{ rowId: 'r1', tagLoop: 'MP77777' }]);
    expect(api.generate).toHaveBeenCalledTimes(1);
    expect(page.job()?.generatedChecksum).toBe('zzz');
  });

  it('does not duplicate generate while busy', async () => {
    page.job.set({ ...structuredClone(job), status: 'ASSIGNED', startTagLoop: 'MP00010' });
    page.startTagLoop = 'MP00010';
    page.busy.set(true);
    await page.generate();
    expect(api.generate).not.toHaveBeenCalled();
  });

  it('keeps seller edits sticky when changing start value', async () => {
    page.job.set(structuredClone(job));
    page.startTagLoop = 'MP00010';
    page.setRowEdit(job.rows[1], 'MP99999');
    await page.assign();
    expect(page.job()?.rows.find((r) => r.id === 'r2')?.sellerEdited).toBe(true);
    expect(Object.keys(page.rowEdits)).toContain('r2');
    expect(page.rowEdits['r2']).toBe('MP99999');
    // Derived row should not be sticky in rowEdits
    expect(page.rowEdits['r1']).toBeUndefined();

    page.onStartChanged('MP00020');
    await page.assign();
    const secondOverrides = api.assign.mock.calls.at(-1)![3] as { rowId: string; tagLoop: string }[];
    expect(secondOverrides).toEqual([{ rowId: 'r2', tagLoop: 'MP99999' }]);
  });

  it('blocks complete after failed reupload and allows after match', async () => {
    page.job.set({
      ...structuredClone(job),
      status: 'GENERATED',
      generatedChecksum: 'zzz',
      reuploadMatch: false,
    });
    expect(page.canCompleteNow()).toBe(false);

    api.reupload.mockResolvedValueOnce({
      ...structuredClone(job),
      status: 'REUPLOAD_VALIDATED',
      generatedChecksum: 'zzz',
      reuploadMatch: true,
      reuploadChecksum: 'ok',
    });
    page.job.set({
      ...structuredClone(job),
      status: 'GENERATED',
      generatedChecksum: 'zzz',
      reuploadMatch: null,
    });
    const input = document.createElement('input');
    Object.defineProperty(input, 'files', {
      value: [new File(['x'], 'ok.xlsx')],
    });
    await page.onReuploadSelected({ target: input } as unknown as Event);
    expect(page.canCompleteNow()).toBe(true);
  });

  it('disables terminal job actions', async () => {
    page.job.set({
      ...structuredClone(job),
      status: 'COMPLETED',
      generatedChecksum: 'zzz',
      completedAt: '2026-01-02T00:00:00Z',
    });
    expect(page.canImportSource()).toBe(false);
    expect(page.canReuploadNow()).toBe(false);
    expect(page.canCompleteNow()).toBe(false);
    expect(page.canDownloadNow()).toBe(true);
    await page.complete();
    expect(api.complete).not.toHaveBeenCalled();
  });

  it('surfaces 409 conflicts and 413 upload limits via parseApiError', async () => {
    api.assign.mockRejectedValueOnce(
      new HttpErrorResponse({
        status: 409,
        error: { message: 'Tag Loop already reserved for this connection: MP1', code: 'CONFLICT' },
      }),
    );
    page.job.set(structuredClone(job));
    page.startTagLoop = 'MP1';
    await page.assign();
    expect(page.error()).toContain('already reserved');

    api.importSource.mockRejectedValueOnce(
      new HttpErrorResponse({
        status: 413,
        error: { message: 'File exceeds the 5 MB upload limit', code: 'PAYLOAD_TOO_LARGE' },
      }),
    );
    page.job.set({ ...structuredClone(job), status: 'CREATED' });
    const input = document.createElement('input');
    Object.defineProperty(input, 'files', {
      value: [new File(['x'], 'big.xlsx')],
    });
    await page.onSourceSelected({ target: input } as unknown as Event);
    expect(page.error()).toContain('5 MB');
  });

  it('reports refresh failure after successful mutation without undoing success', async () => {
    api.listJobs.mockRejectedValueOnce(new HttpErrorResponse({ status: 500, error: { message: 'boom' } }));
    page.job.set({
      ...structuredClone(job),
      status: 'REUPLOAD_VALIDATED',
      generatedChecksum: 'zzz',
      reuploadMatch: true,
    });
    await page.complete();
    expect(api.complete).toHaveBeenCalled();
    expect(page.job()?.status).toBe('COMPLETED');
    expect(page.message()).toMatch(/completed.*refreshing/i);
  });

  it('preserves Pack Log IDs as strings including leading zeros and unsafe integers', () => {
    page.job.set(structuredClone(job));
    expect(page.packLogLabel(job.rows[0])).toBe(hugePackLog);
    expect(page.packLogLabel(job.rows[1])).toBe('00123');
    // String form stays exact; Number would lose precision for many unsafe integers.
    expect(page.packLogLabel(job.rows[0])).toBe('9007199254740993');
    expect(String(Number('9007199254740993'))).toBe('9007199254740992');
  });

  it('clears stale download messaging on 404', async () => {
    page.job.set({
      ...structuredClone(job),
      status: 'GENERATED',
      generatedChecksum: 'zzz',
    });
    api.download.mockRejectedValueOnce(new HttpErrorResponse({ status: 404, error: { message: 'missing' } }));
    await page.download();
    expect(page.error()).toMatch(/not available|Regenerate/i);
  });
});
