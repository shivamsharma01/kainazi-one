import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import {
  asPackLogId,
  canAssign,
  canComplete,
  canDownload,
  canGenerate,
  canImportSource,
  canReupload,
  canUploadTemplate,
  isTerminalStatus,
} from './tag-loop-lifecycle';
import { TagLoopJob, TagLoopRow, TagLoopTemplate } from './tag-loop.models';
import { TagLoopService } from './tag-loop.service';

type Step = 1 | 2 | 3 | 4 | 5 | 6 | 7;

@Component({
  selector: 'app-tag-loop-workflow',
  imports: [FormsModule, RouterLink, DatePipe, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './tag-loop-workflow.html',
  styleUrl: './marketplace.scss',
})
export class TagLoopWorkflowPage implements OnInit {
  connectionId = '';
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly fieldErrors = signal<{ field: string; message: string }[]>([]);
  readonly message = signal<string | null>(null);
  readonly jobs = signal<TagLoopJob[]>([]);
  readonly job = signal<TagLoopJob | null>(null);
  readonly templates = signal<TagLoopTemplate[]>([]);
  readonly step = signal<Step>(1);
  readonly stepLabels = [
    'Upload pack log',
    'Upload template',
    'Review rows',
    'Set numbers',
    'Preview',
    'Download & check',
    'Finish',
  ];
  startTagLoop = '';
  /** Explicit seller overrides only (not every assigned/generated value). */
  rowEdits: Record<string, string> = {};
  private readonly editsDirty = signal(false);
  private uploadGeneration = 0;

  readonly eligibleRows = computed(() =>
    (this.job()?.rows ?? []).filter((r) =>
      ['ELIGIBLE', 'WARNING', 'ASSIGNED'].includes(r.rowStatus),
    ),
  );
  readonly rejectedRows = computed(() =>
    (this.job()?.rows ?? []).filter((r) => r.rowStatus === 'REJECTED'),
  );

  readonly canImportSource = computed(() => {
    const job = this.job();
    return !!job && canImportSource(job.status);
  });
  readonly canUploadTemplate = computed(() => {
    const job = this.job();
    return !!job && canUploadTemplate(job.status);
  });
  readonly canAssignNow = computed(() => {
    const job = this.job();
    return !!job && canAssign(job.status) && job.eligibleRowCount > 0;
  });
  readonly canGenerateNow = computed(() => {
    const job = this.job();
    this.editsDirty();
    return !!job && (canGenerate(job.status) || this.hasUnsavedAssignmentChanges());
  });
  readonly canDownloadNow = computed(() => canDownload(this.job()));
  readonly canReuploadNow = computed(() => {
    const job = this.job();
    return !!job && canReupload(job.status);
  });
  readonly canCompleteNow = computed(() => canComplete(this.job()));
  readonly isTerminal = computed(() => {
    const job = this.job();
    return !!job && isTerminalStatus(job.status);
  });

  constructor(
    private readonly route: ActivatedRoute,
    private readonly tagLoops: TagLoopService,
  ) {}

  ngOnInit(): void {
    this.connectionId = this.route.snapshot.paramMap.get('connectionId') ?? '';
    void this.refreshList();
  }

  async refreshList(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    this.fieldErrors.set([]);
    try {
      const [jobs, templates] = await Promise.all([
        this.tagLoops.listJobs(this.connectionId),
        this.tagLoops.listTemplates(this.connectionId),
      ]);
      this.jobs.set(jobs);
      this.templates.set(templates);
      if (this.job()) {
        const latest = jobs.find((j) => j.id === this.job()!.id);
        if (latest) {
          await this.openJob(latest.id, { quiet: true });
        }
      }
    } catch (err) {
      this.applyError(err);
    } finally {
      this.loading.set(false);
    }
  }

  async startNewJob(): Promise<void> {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.fieldErrors.set([]);
    try {
      const created = await this.tagLoops.createJob(this.connectionId);
      this.applyJob(created);
      this.step.set(1);
      this.message.set('New Tag Loop job started.');
      try {
        await this.refreshListQuiet();
      } catch {
        this.message.set(
          'Job created, but refreshing the list failed. Re-open the job if details look stale.',
        );
      }
    } catch (err) {
      this.applyError(err);
    } finally {
      this.busy.set(false);
    }
  }

  async openJob(jobId: string, opts?: { quiet?: boolean }): Promise<void> {
    if (!opts?.quiet) {
      this.busy.set(true);
      this.error.set(null);
      this.fieldErrors.set([]);
    }
    try {
      const job = await this.tagLoops.getJob(this.connectionId, jobId);
      this.applyJob(job);
      this.step.set(this.inferStep(job));
    } catch (err) {
      this.applyError(err);
    } finally {
      if (!opts?.quiet) {
        this.busy.set(false);
      }
    }
  }

  async onSourceSelected(event: Event): Promise<void> {
    const file = this.fileFrom(event);
    if (!file || !this.job() || !this.canImportSource()) {
      return;
    }
    const generation = ++this.uploadGeneration;
    await this.run(async () => {
      const job = await this.tagLoops.importSource(this.connectionId, this.job()!.id, file);
      if (generation !== this.uploadGeneration) {
        return;
      }
      this.applyJob(job);
      this.step.set(2);
      this.message.set(`Imported ${job.sourceRowCount} pack log rows.`);
    });
  }

  async onTemplateSelected(event: Event): Promise<void> {
    const file = this.fileFrom(event);
    if (!file || !this.job() || !this.canUploadTemplate()) {
      return;
    }
    const generation = ++this.uploadGeneration;
    await this.run(async () => {
      const job = await this.tagLoops.uploadTemplate(this.connectionId, this.job()!.id, file);
      if (generation !== this.uploadGeneration) {
        return;
      }
      this.applyJob(job);
      this.step.set(3);
      this.message.set('Official template loaded. Review row validation next.');
      try {
        await this.refreshListQuiet();
      } catch {
        this.message.set(
          'Template loaded, but refreshing the list failed. Re-open the job if details look stale.',
        );
      }
    });
  }

  async selectSavedTemplate(templateId: string): Promise<void> {
    if (!this.job() || !this.canUploadTemplate()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.selectTemplate(this.connectionId, this.job()!.id, templateId);
      this.applyJob(job);
      this.step.set(3);
      this.message.set('Selected a previously uploaded template version.');
    });
  }

  goAssign(): void {
    if (!this.canAssignNow()) {
      return;
    }
    this.step.set(4);
  }

  onStartChanged(value: string): void {
    this.startTagLoop = value;
    this.editsDirty.set(true);
  }

  displayAssigned(row: TagLoopRow): string {
    if (Object.prototype.hasOwnProperty.call(this.rowEdits, row.id)) {
      return this.rowEdits[row.id];
    }
    return row.assignedTagLoop ?? row.proposedTagLoop ?? '';
  }

  setRowEdit(row: TagLoopRow, value: string): void {
    this.rowEdits[row.id] = value;
    this.editsDirty.set(true);
  }

  isExplicitEdit(row: TagLoopRow): boolean {
    return (
      row.sellerEdited ||
      (Object.prototype.hasOwnProperty.call(this.rowEdits, row.id) &&
        this.rowEdits[row.id].trim() !== (row.proposedTagLoop ?? '').trim())
    );
  }

  packLogLabel(row: TagLoopRow): string {
    return asPackLogId(row.packLogId) || '—';
  }

  async assign(): Promise<void> {
    if (!this.job() || this.busy() || !this.startTagLoop.trim()) {
      return;
    }
    if (!canAssign(this.job()!.status) && !this.hasUnsavedAssignmentChanges()) {
      this.error.set('Reconcile source and template before assigning Tag Loops.');
      return;
    }
    await this.run(async () => {
      await this.persistAssignment();
      this.step.set(5);
      this.message.set('Tag Loop sequence saved. Review before generating.');
    });
  }

  /**
   * Persists current start + explicit overrides, then generates so the workbook
   * always matches what the seller sees.
   */
  async generate(): Promise<void> {
    if (!this.job() || this.busy()) {
      return;
    }
    await this.run(async () => {
      if (this.hasUnsavedAssignmentChanges() || this.job()!.status === 'RECONCILED') {
        await this.persistAssignment();
      }
      if (!canGenerate(this.job()!.status)) {
        throw new HttpErrorResponse({
          status: 409,
          error: { message: 'Confirm Tag Loop assignments before generating the workbook', code: 'CONFLICT' },
        });
      }
      const job = await this.tagLoops.generate(this.connectionId, this.job()!.id);
      this.applyJob(job);
      this.step.set(6);
      this.message.set('Workbook generated. Download it, then upload to the Myntra portal yourself.');
    });
  }

  async download(): Promise<void> {
    if (!this.job() || this.busy() || !this.canDownloadNow()) {
      return;
    }
    await this.run(async () => {
      try {
        const blob = await this.tagLoops.download(this.connectionId, this.job()!.id);
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = `bulk-order-tag-loops-${this.job()!.id}.xlsx`;
        anchor.click();
        URL.revokeObjectURL(url);
        this.message.set('Download started for the current generated workbook.');
      } catch (err) {
        const parsed = parseApiError(err, 'Download failed');
        if (parsed.status === 404 || parsed.isConflict) {
          this.message.set(null);
          throw new HttpErrorResponse({
          status: 404,
          error: {
            message:
              'Current workbook is not available. Regenerate after saving assignments, then download again.',
            code: 'NOT_FOUND',
          },
        });
        }
        throw err;
      }
    });
  }

  async onReuploadSelected(event: Event): Promise<void> {
    const file = this.fileFrom(event);
    if (!file || !this.job() || !this.canReuploadNow()) {
      return;
    }
    const generation = ++this.uploadGeneration;
    await this.run(async () => {
      const job = await this.tagLoops.reupload(this.connectionId, this.job()!.id, file);
      if (generation !== this.uploadGeneration) {
        return;
      }
      this.applyJob(job);
      if (job.reuploadMatch) {
        this.message.set('Re-upload accepted — workbook matches the current generated assignments.');
      } else {
        this.message.set(null);
        this.error.set(
          'Re-upload validation failed. Completion is blocked until you upload a matching workbook or regenerate.',
        );
      }
    });
  }

  async complete(): Promise<void> {
    if (!this.job() || this.busy() || !this.canCompleteNow()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.complete(this.connectionId, this.job()!.id);
      this.applyJob(job);
      this.step.set(7);
      this.message.set(
        'Job completed in Kainazi One. Upload the Excel file in the Myntra seller portal when ready.',
      );
      try {
        await this.refreshListQuiet();
      } catch {
        this.message.set(
          'Job completed, but refreshing the list failed. Re-open the job if details look stale.',
        );
      }
    });
  }

  rowLabel(row: TagLoopRow): string {
    return `${this.packLogLabel(row)} / ${row.skuCode ?? '—'}`;
  }

  rowInputId(row: TagLoopRow): string {
    return `tag-loop-row-${row.id}`;
  }

  /** Exposed for tests. */
  hasUnsavedAssignmentChanges(): boolean {
    const job = this.job();
    if (!job) {
      return false;
    }
    if (this.startTagLoop.trim() !== (job.startTagLoop ?? '').trim()) {
      return true;
    }
    if (this.editsDirty()) {
      return true;
    }
    for (const [rowId, value] of Object.entries(this.rowEdits)) {
      const row = job.rows.find((r) => r.id === rowId);
      if (!row) {
        continue;
      }
      if (value.trim() !== (row.assignedTagLoop ?? '').trim()) {
        return true;
      }
    }
    return false;
  }

  private async persistAssignment(): Promise<void> {
    const job = this.job();
    if (!job) {
      return;
    }
    const start = this.startTagLoop.trim();
    if (!start) {
      throw new HttpErrorResponse({
        status: 400,
        error: { message: 'Starting Tag Loop value is required', code: 'BAD_REQUEST' },
      });
    }
    const overrides = Object.entries(this.rowEdits)
      .filter(([, value]) => value.trim())
      .map(([rowId, tagLoop]) => ({ rowId, tagLoop: tagLoop.trim() }));
    const updated = await this.tagLoops.assign(this.connectionId, job.id, start, overrides);
    this.applyJob(updated);
  }

  private applyJob(job: TagLoopJob): void {
    this.job.set(job);
    this.startTagLoop = job.startTagLoop ?? '';
    this.rowEdits = {};
    for (const row of job.rows) {
      // Only seller-edited values become sticky overrides; derived sequence values regenerate with start.
      if (row.sellerEdited && row.assignedTagLoop) {
        this.rowEdits[row.id] = row.assignedTagLoop;
      }
    }
    this.editsDirty.set(false);
  }

  private inferStep(job: TagLoopJob): Step {
    switch (job.status) {
      case 'CREATED':
        return 1;
      case 'SOURCE_LOADED':
        return 2;
      case 'TEMPLATE_READY':
      case 'RECONCILED':
        return 3;
      case 'ASSIGNED':
        return 5;
      case 'GENERATED':
      case 'REUPLOAD_VALIDATED':
        return 6;
      case 'COMPLETED':
      case 'FAILED':
        return 7;
      default:
        return 1;
    }
  }

  private fileFrom(event: Event): File | null {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    input.value = '';
    return file;
  }

  private async refreshListQuiet(): Promise<void> {
    const [jobs, templates] = await Promise.all([
      this.tagLoops.listJobs(this.connectionId),
      this.tagLoops.listTemplates(this.connectionId),
    ]);
    this.jobs.set(jobs);
    this.templates.set(templates);
  }

  private async run(work: () => Promise<void>): Promise<void> {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.fieldErrors.set([]);
    try {
      await work();
    } catch (err) {
      this.applyError(err);
    } finally {
      this.busy.set(false);
    }
  }

  private applyError(err: unknown): void {
    const parsed = parseApiError(err);
    let message = parsed.message;
    if (parsed.isConflict) {
      message = parsed.message || 'This action conflicts with the current job state.';
    } else if (parsed.isPayloadTooLarge) {
      message = parsed.message || 'File exceeds the 5 MB upload limit.';
    } else if (parsed.isServerError) {
      message = 'Something went wrong on the server. Try again, or reopen the job.';
    }
    this.error.set(message);
    this.fieldErrors.set(parsed.fieldErrors);
  }
}
