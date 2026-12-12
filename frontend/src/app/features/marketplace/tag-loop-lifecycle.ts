import { TagLoopJob, TagLoopJobStatus } from './tag-loop.models';

const TERMINAL: ReadonlySet<TagLoopJobStatus> = new Set(['COMPLETED', 'FAILED']);

export function isTerminalStatus(status: TagLoopJobStatus): boolean {
  return TERMINAL.has(status);
}

export function canImportSource(status: TagLoopJobStatus): boolean {
  return !isTerminalStatus(status);
}

export function canUploadTemplate(status: TagLoopJobStatus): boolean {
  return !isTerminalStatus(status);
}

export function canAssign(status: TagLoopJobStatus): boolean {
  return (
    status === 'RECONCILED' ||
    status === 'ASSIGNED' ||
    status === 'GENERATED' ||
    status === 'REUPLOAD_VALIDATED'
  );
}

export function canGenerate(status: TagLoopJobStatus): boolean {
  return status === 'ASSIGNED' || status === 'GENERATED' || status === 'REUPLOAD_VALIDATED';
}

/** Backend allows download only for GENERATED / REUPLOAD_VALIDATED / COMPLETED with a current key. */
export function canDownload(job: TagLoopJob | null): boolean {
  if (!job?.generatedChecksum) {
    return false;
  }
  return (
    job.status === 'GENERATED' ||
    job.status === 'REUPLOAD_VALIDATED' ||
    job.status === 'COMPLETED'
  );
}

export function canReupload(status: TagLoopJobStatus): boolean {
  return status === 'GENERATED' || status === 'REUPLOAD_VALIDATED';
}

/**
 * Completion is allowed from GENERATED (no failed reupload) or REUPLOAD_VALIDATED (match true).
 * A failed reupload sets reuploadMatch=false and blocks completion.
 */
export function canComplete(job: TagLoopJob | null): boolean {
  if (!job || isTerminalStatus(job.status) || !job.generatedChecksum) {
    return false;
  }
  if (job.reuploadMatch === false) {
    return false;
  }
  return job.status === 'GENERATED' || job.status === 'REUPLOAD_VALIDATED';
}

/** Keep Pack Log IDs as exact strings — never coerce through Number. */
export function asPackLogId(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value);
}

export function packLogIdsEqual(left: unknown, right: unknown): boolean {
  return asPackLogId(left) === asPackLogId(right);
}
