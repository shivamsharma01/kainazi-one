import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TagLoopJob, TagLoopRow, TagLoopTemplate } from './tag-loop.models';
import { TagLoopService } from './tag-loop.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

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
  rowEdits: Record<string, string> = {};

  readonly eligibleRows = computed(() =>
    (this.job()?.rows ?? []).filter((r) =>
      ['ELIGIBLE', 'WARNING', 'ASSIGNED'].includes(r.rowStatus),
    ),
  );
  readonly rejectedRows = computed(() =>
    (this.job()?.rows ?? []).filter((r) => r.rowStatus === 'REJECTED'),
  );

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
          await this.openJob(latest.id);
        }
      }
    } catch (err) {
      this.error.set(this.errMessage(err));
    } finally {
      this.loading.set(false);
    }
  }

  async startNewJob(): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      const created = await this.tagLoops.createJob(this.connectionId);
      this.job.set(created);
      this.step.set(1);
      this.message.set('New Tag Loop job started.');
      await this.refreshList();
    } catch (err) {
      this.error.set(this.errMessage(err));
    } finally {
      this.busy.set(false);
    }
  }

  async openJob(jobId: string): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      const job = await this.tagLoops.getJob(this.connectionId, jobId);
      this.job.set(job);
      this.startTagLoop = job.startTagLoop ?? '';
      this.rowEdits = {};
      for (const row of job.rows) {
        if (row.assignedTagLoop) {
          this.rowEdits[row.id] = row.assignedTagLoop;
        }
      }
      this.step.set(this.inferStep(job));
    } catch (err) {
      this.error.set(this.errMessage(err));
    } finally {
      this.busy.set(false);
    }
  }

  async onSourceSelected(event: Event): Promise<void> {
    const file = this.fileFrom(event);
    if (!file || !this.job()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.importSource(this.connectionId, this.job()!.id, file);
      this.job.set(job);
      this.step.set(2);
      this.message.set(`Imported ${job.sourceRowCount} pack log rows.`);
    });
  }

  async onTemplateSelected(event: Event): Promise<void> {
    const file = this.fileFrom(event);
    if (!file || !this.job()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.uploadTemplate(this.connectionId, this.job()!.id, file);
      this.job.set(job);
      this.step.set(3);
      this.message.set('Official template loaded. Review row validation next.');
      await this.refreshList();
    });
  }

  async selectSavedTemplate(templateId: string): Promise<void> {
    if (!this.job()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.selectTemplate(this.connectionId, this.job()!.id, templateId);
      this.job.set(job);
      this.step.set(3);
      this.message.set('Selected a previously uploaded template version.');
    });
  }

  goAssign(): void {
    this.step.set(4);
  }

  async assign(): Promise<void> {
    if (!this.job()) {
      return;
    }
    const overrides = Object.entries(this.rowEdits)
      .filter(([, value]) => value.trim())
      .map(([rowId, tagLoop]) => ({ rowId, tagLoop: tagLoop.trim() }));
    await this.run(async () => {
      const job = await this.tagLoops.assign(
        this.connectionId,
        this.job()!.id,
        this.startTagLoop.trim(),
        overrides,
      );
      this.job.set(job);
      for (const row of job.rows) {
        if (row.assignedTagLoop) {
          this.rowEdits[row.id] = row.assignedTagLoop;
        }
      }
      this.step.set(5);
      this.message.set('Tag Loop sequence proposed. Review before generating.');
    });
  }

  async generate(): Promise<void> {
    if (!this.job()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.generate(this.connectionId, this.job()!.id);
      this.job.set(job);
      this.step.set(6);
      this.message.set('Workbook generated. Download it, then upload to the Myntra portal yourself.');
    });
  }

  async download(): Promise<void> {
    if (!this.job()) {
      return;
    }
    await this.run(async () => {
      const blob = await this.tagLoops.download(this.connectionId, this.job()!.id);
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = `bulk-order-tag-loops-${this.job()!.id}.xlsx`;
      anchor.click();
      URL.revokeObjectURL(url);
      this.message.set('Download started.');
    });
  }

  async onReuploadSelected(event: Event): Promise<void> {
    const file = this.fileFrom(event);
    if (!file || !this.job()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.reupload(this.connectionId, this.job()!.id, file);
      this.job.set(job);
      this.message.set(
        job.reuploadMatch
          ? 'Re-uploaded workbook matches the generated assignments.'
          : 'Re-uploaded workbook differs from the generated version — review before portal upload.',
      );
    });
  }

  async complete(): Promise<void> {
    if (!this.job()) {
      return;
    }
    await this.run(async () => {
      const job = await this.tagLoops.complete(this.connectionId, this.job()!.id);
      this.job.set(job);
      this.step.set(7);
      this.message.set(
        'Job completed in Kainazi One. Upload the Excel file in the Myntra seller portal when ready.',
      );
      await this.refreshList();
    });
  }

  rowLabel(row: TagLoopRow): string {
    return `${row.packLogId ?? '—'} / ${row.skuCode ?? '—'}`;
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

  private async run(work: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await work();
    } catch (err) {
      this.error.set(this.errMessage(err));
    } finally {
      this.busy.set(false);
    }
  }

  private errMessage(err: unknown): string {
    const http = err as { error?: { message?: string }; message?: string };
    return http?.error?.message || http?.message || 'Request failed';
  }
}
