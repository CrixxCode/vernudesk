import { TicketPriority, TicketStatus } from './tickets.service';

/**
 * What the screens offer, mirroring the rules the backend enforces. The server stays the
 * authority: it answers 409 to a transition it doesn't allow and 400/413 to a file it rejects,
 * whatever this file says.
 */

export const STATUS_LABELS: Record<TicketStatus, string> = {
  NEW: 'New',
  IN_PROGRESS: 'In progress',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed',
};

export const PRIORITY_LABELS: Record<TicketPriority, string> = { LOW: 'Low', MEDIUM: 'Medium', HIGH: 'High' };
export const PRIORITIES: readonly TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH'];

/** Guided transitions (VD-041). A closed ticket is final. */
const NEXT: Record<TicketStatus, readonly TicketStatus[]> = {
  NEW: ['IN_PROGRESS', 'RESOLVED'],
  IN_PROGRESS: ['RESOLVED'],
  RESOLVED: ['IN_PROGRESS', 'CLOSED'],
  CLOSED: [],
};

export interface Transition {
  to: TicketStatus;
  label: string;
  /** Final: the screen asks for confirmation first. */
  final: boolean;
}

export function transitionsFrom(status: TicketStatus): Transition[] {
  return (NEXT[status] ?? []).map((to) => ({
    to,
    label: to === 'IN_PROGRESS' ? (status === 'RESOLVED' ? 'Reopen' : 'Start work') : to === 'RESOLVED' ? 'Resolve' : 'Close ticket',
    final: to === 'CLOSED',
  }));
}

export function isOpen(status: TicketStatus): boolean {
  return status === 'NEW' || status === 'IN_PROGRESS';
}

// ---- Attachments (ADR-0009) ----

export const MAX_FILE_BYTES = 10 * 1024 * 1024;
export const MAX_FILES = 5;
export const FILE_ACCEPT = '.pdf,.png,.jpg,.jpeg,.webp,.txt,.log,.csv';
export const FILE_RULE = 'PDF, PNG, JPEG, WebP or text (.txt, .log, .csv). Up to 5 files, 10\u00a0MB each.';
const EXTENSIONS = new Set(['pdf', 'png', 'jpg', 'jpeg', 'webp', 'txt', 'log', 'csv']);

export interface FileCheck {
  accepted: File[];
  errors: string[];
}

/**
 * A first check in the browser, so a wrong file is caught before sending. Only by extension and
 * size: the server detects the real type from the content.
 */
export function checkFiles(current: readonly File[], incoming: readonly File[]): FileCheck {
  const accepted: File[] = [];
  const errors: string[] = [];
  for (const file of incoming) {
    const dot = file.name.lastIndexOf('.');
    const extension = dot > 0 ? file.name.slice(dot + 1).toLowerCase() : '';
    if (!EXTENSIONS.has(extension)) {
      errors.push(`${file.name}: this type of file isn't allowed.`);
    } else if (file.size === 0) {
      errors.push(`${file.name}: the file is empty.`);
    } else if (file.size > MAX_FILE_BYTES) {
      errors.push(`${file.name}: the file is larger than 10\u00a0MB.`);
    } else if (current.length + accepted.length >= MAX_FILES) {
      errors.push(`${file.name}: you can attach up to 5 files at a time.`);
    } else {
      accepted.push(file);
    }
  }
  return { accepted, errors };
}

export function fileSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes}\u00a0B`;
  }
  if (bytes < 1024 * 1024) {
    return `${Math.round(bytes / 1024)}\u00a0KB`;
  }
  return `${(bytes / 1024 / 1024).toFixed(1)}\u00a0MB`;
}

export function isImage(name: string): boolean {
  return /\.(png|jpe?g|webp)$/i.test(name);
}
