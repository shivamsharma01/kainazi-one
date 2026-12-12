import { describe, expect, it } from 'vitest';
import {
  asPackLogId,
  canAssign,
  canComplete,
  canDownload,
  canGenerate,
  canImportSource,
  canReupload,
  isTerminalStatus,
  packLogIdsEqual,
} from './tag-loop-lifecycle';
import { TagLoopJob } from './tag-loop.models';

function job(partial: Partial<TagLoopJob>): TagLoopJob {
  return {
    id: 'job-1',
    channelConnectionId: 'conn-1',
    status: 'GENERATED',
    sourceFilename: null,
    sourceChecksum: null,
    sourceByteSize: null,
    templateId: null,
    templateChecksum: null,
    templateHeaderFingerprint: null,
    startTagLoop: null,
    sequenceRule: 'SELLER_CONFIRMED_CONSECUTIVE',
    generatedChecksum: 'abc',
    generatedByteSize: 1,
    reuploadChecksum: null,
    reuploadMatch: null,
    sourceRowCount: 0,
    eligibleRowCount: 0,
    rejectedRowCount: 0,
    warningCount: 0,
    continuityWarnings: [],
    rows: [],
    audit: [],
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
    completedAt: null,
    ...partial,
  };
}

describe('tag-loop-lifecycle', () => {
  it('marks COMPLETED and FAILED as terminal', () => {
    expect(isTerminalStatus('COMPLETED')).toBe(true);
    expect(isTerminalStatus('FAILED')).toBe(true);
    expect(isTerminalStatus('GENERATED')).toBe(false);
    expect(canImportSource('COMPLETED')).toBe(false);
    expect(canReupload('COMPLETED')).toBe(false);
  });

  it('gates assign/generate/download/complete by status', () => {
    expect(canAssign('RECONCILED')).toBe(true);
    expect(canAssign('CREATED')).toBe(false);
    expect(canGenerate('ASSIGNED')).toBe(true);
    expect(canGenerate('RECONCILED')).toBe(false);
    expect(canDownload(job({ status: 'ASSIGNED', generatedChecksum: 'x' }))).toBe(false);
    expect(canDownload(job({ status: 'GENERATED' }))).toBe(true);
    expect(canDownload(job({ status: 'COMPLETED' }))).toBe(true);
    expect(canComplete(job({ status: 'GENERATED', reuploadMatch: null }))).toBe(true);
    expect(canComplete(job({ status: 'GENERATED', reuploadMatch: false }))).toBe(false);
    expect(canComplete(job({ status: 'REUPLOAD_VALIDATED', reuploadMatch: true }))).toBe(true);
    expect(canComplete(job({ status: 'COMPLETED' }))).toBe(false);
  });

  it('keeps Pack Log IDs as exact strings beyond MAX_SAFE_INTEGER', () => {
    const huge = '9007199254740993';
    expect(asPackLogId(huge)).toBe(huge);
    expect(asPackLogId(huge)).not.toBe(String(Number(huge)));
    expect(packLogIdsEqual(huge, '9007199254740993')).toBe(true);
    expect(asPackLogId('00123')).toBe('00123');
  });
});
