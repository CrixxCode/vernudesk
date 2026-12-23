import { IconName } from '../shared/icon';
import { OrganizationRole } from '../organizations/organizations.service';

/**
 * What the interface offers to each role, mirroring permission matrix v1 (ADR-0006). This is
 * presentation only: it decides which links and buttons appear. Every request is still
 * authorized by the backend, which answers 403/404 whatever the interface shows.
 */
export interface RoleCapabilities {
  /** `members:read` */
  readMembers: boolean;
  /** `invitations:read` */
  readInvitations: boolean;
  /** `invitations:manage` */
  manageInvitations: boolean;
  /** `members:manage_admins`: invite and revoke ADMIN invitations. */
  manageAdmins: boolean;
  /**
   * Staff work on tickets: `tickets:read_all`, `tickets:update`, `tickets:assign` and
   * `ticket_comments:internal`, which matrix v1 grants together to OWNER, ADMIN and AGENT.
   * Without it, `tickets:read_own`: only the account's own requests and their public comments.
   */
  workTickets: boolean;
  /** `knowledge:manage`: write, publish, index and delete documents, drafts included. */
  manageKnowledge: boolean;
  /** `knowledge:read_internal`: published documents of any visibility. Without it, only shared ones. */
  readInternalKnowledge: boolean;
}

const STAFF = { readMembers: true, workTickets: true, readInternalKnowledge: true };
const CAPABILITIES: Record<OrganizationRole, RoleCapabilities> = {
  OWNER: { ...STAFF, readInvitations: true, manageInvitations: true, manageAdmins: true, manageKnowledge: true },
  ADMIN: { ...STAFF, readInvitations: true, manageInvitations: true, manageAdmins: false, manageKnowledge: true },
  AGENT: { ...STAFF, readInvitations: false, manageInvitations: false, manageAdmins: false, manageKnowledge: false },
  CUSTOMER: {
    readMembers: false,
    readInvitations: false,
    manageInvitations: false,
    manageAdmins: false,
    workTickets: false,
    manageKnowledge: false,
    readInternalKnowledge: false,
  },
};

const NONE: RoleCapabilities = {
  readMembers: false,
  readInvitations: false,
  manageInvitations: false,
  manageAdmins: false,
  workTickets: false,
  manageKnowledge: false,
  readInternalKnowledge: false,
};

export function capabilitiesOf(role: OrganizationRole): RoleCapabilities {
  return CAPABILITIES[role] ?? NONE;
}

/** A sidebar entry; `path` is relative to `/o/:organizationId`. */
export interface NavigationEntry {
  path: '' | 'tickets' | 'knowledge' | 'members' | 'invitations';
  label: string;
  icon: IconName;
}

export interface NavigationGroup {
  label: string;
  entries: NavigationEntry[];
}

/** "Inbox" for the staff, who see every ticket; "My requests" for a customer. */
export function ticketsLabel(role: OrganizationRole): string {
  return capabilitiesOf(role).workTickets ? $localize`Inbox` : $localize`My requests`;
}

/** The primary action of the top bar. */
export function newTicketLabel(role: OrganizationRole): string {
  return capabilitiesOf(role).workTickets ? $localize`New ticket` : $localize`New request`;
}

/** "Knowledge" for the staff; "Help articles" for a customer, who only reads what is shared (VD-S3-07). */
export function knowledgeLabel(role: OrganizationRole): string {
  return capabilitiesOf(role).workTickets ? $localize`Knowledge` : $localize`Help articles`;
}

/**
 * Sidebar of the Application Shell (VD-S1-10). The sections built so far: dashboard and audit
 * join when their stories are built.
 */
export function navigationFor(role: OrganizationRole): NavigationGroup[] {
  const can = capabilitiesOf(role);
  const organization: NavigationEntry[] = [];
  if (can.readMembers) {
    organization.push({ path: 'members', label: $localize`Members`, icon: 'users' });
  }
  if (can.readInvitations) {
    organization.push({ path: 'invitations', label: $localize`Invitations`, icon: 'mail-plus' });
  }
  const workspace: NavigationEntry[] = [
    { path: '', label: $localize`Home`, icon: 'home' },
    { path: 'tickets', label: ticketsLabel(role), icon: can.workTickets ? 'inbox' : 'ticket' },
    { path: 'knowledge', label: knowledgeLabel(role), icon: 'book' },
  ];
  const groups: NavigationGroup[] = [{ label: $localize`Workspace`, entries: workspace }];
  if (organization.length > 0) {
    groups.push({ label: $localize`Organization`, entries: organization });
  }
  return groups;
}

/** Initials for avatars and organization tiles: "Northwind Support" → "NS". */
export function initialsOf(name: string | null | undefined): string {
  const words = (name ?? '').trim().split(/\s+/).filter(Boolean);
  const letters = words.length > 1 ? words[0][0] + words[1][0] : (words[0] ?? '').slice(0, 2);
  return letters.toUpperCase() || '?';
}

/** One of four tints for an avatar, stable for the same name, so a list doesn't look uniform. */
export function avatarToneOf(name: string | null | undefined): number {
  let hash = 0;
  for (const character of name ?? '') {
    hash = (hash * 31 + character.codePointAt(0)!) >>> 0;
  }
  return hash % 4;
}
