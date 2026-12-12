export type TagLoopJobStatus =
  | 'CREATED'
  | 'SOURCE_LOADED'
  | 'TEMPLATE_READY'
  | 'RECONCILED'
  | 'ASSIGNED'
  | 'GENERATED'
  | 'REUPLOAD_VALIDATED'
  | 'COMPLETED'
  | 'FAILED';

export type TagLoopRowStatus =
  | 'PENDING'
  | 'ELIGIBLE'
  | 'REJECTED'
  | 'WARNING'
  | 'ASSIGNED'
  | 'EXCLUDED';

export interface TagLoopRow {
  id: string;
  sourceRowNumber: number;
  packLogId: string | null;
  skuCode: string | null;
  proposedTagLoop: string | null;
  assignedTagLoop: string | null;
  rowStatus: TagLoopRowStatus;
  issueCode: string | null;
  issueMessage: string | null;
  sellerEdited: boolean;
}

export interface TagLoopAudit {
  id: string;
  eventType: string;
  actorUserId: string | null;
  detailJson: string | null;
  createdAt: string;
}

export interface TagLoopJob {
  id: string;
  channelConnectionId: string;
  status: TagLoopJobStatus;
  sourceFilename: string | null;
  sourceChecksum: string | null;
  sourceByteSize: number | null;
  templateId: string | null;
  templateChecksum: string | null;
  templateHeaderFingerprint: string | null;
  startTagLoop: string | null;
  sequenceRule: string;
  generatedChecksum: string | null;
  generatedByteSize: number | null;
  reuploadChecksum: string | null;
  reuploadMatch: boolean | null;
  sourceRowCount: number;
  eligibleRowCount: number;
  rejectedRowCount: number;
  warningCount: number;
  continuityWarnings: string[];
  rows: TagLoopRow[];
  audit: TagLoopAudit[];
  createdAt: string;
  updatedAt: string;
  completedAt: string | null;
}

export interface TagLoopTemplate {
  id: string;
  originalFilename: string;
  contentChecksum: string;
  byteSize: number;
  headerFingerprint: string;
  sheetName: string;
  active: boolean;
  createdAt: string;
}
