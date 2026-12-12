import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { TagLoopJob } from './tag-loop.models';
import { TagLoopService } from './tag-loop.service';
import { TagLoopWorkflowPage } from './tag-loop-workflow';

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
      packLogId: 'PL-1',
      skuCode: 'SKU-A',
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
  let current: TagLoopJob = { ...job };
  const api = {
    listJobs: vi.fn(async () => [{ ...current, rows: [], audit: [], continuityWarnings: [] }]),
    listTemplates: vi.fn(async () => []),
    createJob: vi.fn(async () => {
      current = { ...job, id: 'job-new', status: 'CREATED', rows: [], audit: [], continuityWarnings: [] };
      return current;
    }),
    getJob: vi.fn(async () => current),
    importSource: vi.fn(async () => {
      current = { ...current, status: 'SOURCE_LOADED' };
      return current;
    }),
    uploadTemplate: vi.fn(async () => {
      current = { ...current, status: 'RECONCILED' };
      return current;
    }),
    assign: vi.fn(async () => {
      current = {
        ...current,
        status: 'ASSIGNED',
        startTagLoop: 'MP1',
        rows: [
          {
            ...job.rows[0],
            proposedTagLoop: 'MP1',
            assignedTagLoop: 'MP1',
            rowStatus: 'ASSIGNED',
          },
        ],
      };
      return current;
    }),
    generate: vi.fn(async () => {
      current = { ...current, status: 'GENERATED', generatedChecksum: 'zzz' };
      return current;
    }),
    download: vi.fn(async () => new Blob(['x'])),
    reupload: vi.fn(async () => {
      current = { ...current, status: 'REUPLOAD_VALIDATED', reuploadMatch: true };
      return current;
    }),
    complete: vi.fn(async () => {
      current = { ...current, status: 'COMPLETED' };
      return current;
    }),
    selectTemplate: vi.fn(),
  };

  beforeEach(async () => {
    current = { ...job };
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
    page.job.set(job);
    page.startTagLoop = 'MP1';
    await page.assign();
    expect(api.assign).toHaveBeenCalled();
    expect(page.step()).toBe(5);
    expect(page.job()?.rows[0].assignedTagLoop).toBe('MP1');
  });

  it('generates and completes with portal reminder', async () => {
    page.job.set({ ...job, status: 'ASSIGNED' });
    await page.generate();
    expect(page.job()?.generatedChecksum).toBe('zzz');
    await page.complete();
    expect(api.complete).toHaveBeenCalled();
    expect(page.step()).toBe(7);
  });

  it('surfaces API errors', async () => {
    api.assign.mockRejectedValueOnce({ error: { message: 'Starting Tag Loop value is required' } });
    page.job.set(job);
    page.startTagLoop = 'MP1';
    await page.assign();
    expect(page.error()).toContain('Starting Tag Loop');
  });
});
