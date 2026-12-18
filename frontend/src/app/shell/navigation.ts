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
}

const CAPABILITIES: Record<OrganizationRole, RoleCapabilities> = {
  OWNER: { readMembers: true, readInvitations: true, manageInvitations: true, manageAdmins: true },
  ADMIN: { readMembers: true, readInvitations: true, manageInvitations: true, manageAdmins: false },
  AGENT: { readMembers: true, readInvitations: false, manageInvitations: false, manageAdmins: false },
  CUSTOMER: { readMembers: false, readInvitations: false, manageInvitations: false, manageAdmins: false },
};

const NONE: RoleCapabilities = { readMembers: false, readInvitations: false, manageInvitations: false, manageAdmins: false };

export function capabilitiesOf(role: OrganizationRole): RoleCapabilities {
  return CAPABILITIES[role] ?? NONE;
}

/** A sidebar entry; `path` is relative to `/o/:organizationId`. */
export interface NavigationEntry {
  path: '' | 'members' | 'invitations';
  label: string;
  icon: IconName;
}

export interface NavigationGroup {
  label: string;
  entries: NavigationEntry[];
}

/**
 * Sidebar of the Application Shell (VD-S1-10). Only the sections that exist in Sprint 1:
 * requests, knowledge, dashboard and audit join when their stories are built.
 */
export function navigationFor(role: OrganizationRole): NavigationGroup[] {
  const can = capabilitiesOf(role);
  const organization: NavigationEntry[] = [];
  if (can.readMembers) {
    organization.push({ path: 'members', label: 'Members', icon: 'users' });
  }
  if (can.readInvitations) {
    organization.push({ path: 'invitations', label: 'Invitations', icon: 'mail-plus' });
  }
  const groups: NavigationGroup[] = [{ label: 'Workspace', entries: [{ path: '', label: 'Home', icon: 'home' }] }];
  if (organization.length > 0) {
    groups.push({ label: 'Organization', entries: organization });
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
