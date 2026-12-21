import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';

import { AuthService } from '../auth/auth.service';
import { AccountOrganization, OrganizationsService, roleLabel } from '../organizations/organizations.service';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { ThemePreference, ThemeService } from '../shared/theme.service';
import { ActiveOrganization } from './active-organization';
import { initialsOf, navigationFor, newTicketLabel, ticketsLabel } from './navigation';
import { ShellCrumb } from './shell-crumb';

const COLLAPSED_KEY = 'vd-sidebar-collapsed';
type Menu = 'account' | 'organization';
const SECTION_LABELS: Record<string, string> = { members: 'Members', invitations: 'Invitations' };
const TICKETS_SECTION = 'tickets';

/**
 * Application Shell (VD-031, VD-S1-10), alternative D as approved in
 * docs/design/shell/direction-approved.md: sidebar on the frame (logo, role-based navigation,
 * account, organization selector at the bottom) that collapses to icons, the work on a raised
 * canvas, and the assistant as a second canvas opened on demand (no AI until Sprint 4).
 *
 * The organization comes from the address, but only the server's answer is trusted: an
 * organization the account cannot open answers 404 and the person goes back to the picker.
 * Showing or hiding entries is presentation; the backend authorizes every request.
 */
@Component({
  selector: 'vd-organization-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon],
  providers: [ActiveOrganization, ShellCrumb],
  templateUrl: './organization-shell.html',
  host: {
    '(document:keydown)': 'onKeydown($event)',
    '(document:click)': 'onDocumentClick($event)',
  },
})
export class OrganizationShell {
  /** From the route (`/o/:organizationId`). Never trusted: the backend checks the membership. */
  readonly organizationId = input.required<string>();

  private readonly organizationsService = inject(OrganizationsService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  protected readonly auth = inject(AuthService);
  protected readonly theme = inject(ThemeService);
  protected readonly active = inject(ActiveOrganization);
  protected readonly crumb = inject(ShellCrumb);

  protected readonly organizations = signal<AccountOrganization[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly collapsed = signal(this.readCollapsed());
  protected readonly assistantOpen = signal(false);
  protected readonly navOpen = signal(false);
  protected readonly openMenu = signal<Menu | null>(null);
  protected readonly signingOut = signal(false);

  protected readonly roleLabel = roleLabel;
  protected readonly initialsOf = initialsOf;
  protected readonly themes: { value: ThemePreference; label: string; icon: 'monitor' | 'sun' | 'moon' }[] = [
    { value: 'system', label: 'System', icon: 'monitor' },
    { value: 'light', label: 'Light', icon: 'sun' },
    { value: 'dark', label: 'Dark', icon: 'moon' },
  ];

  protected readonly navigation = computed(() => {
    const organization = this.active.organization();
    return organization ? navigationFor(organization.role) : [];
  });

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(() => this.router.url),
    ),
    { initialValue: this.router.url },
  );

  /**
   * Label of the open section, from the address. Independent of the role: someone who types the
   * address of a section the sidebar doesn't offer still sees where they are (and the server's 403).
   */
  protected readonly section = computed(() => this.url().split(/[?#]/)[0].split('/')[3] ?? '');
  protected readonly sectionLabel = computed(() => {
    const path = this.section();
    if (path === TICKETS_SECTION) {
      const organization = this.active.organization();
      return organization ? ticketsLabel(organization.role) : 'Tickets';
    }
    return SECTION_LABELS[path] ?? 'Home';
  });
  protected readonly newTicketLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? newTicketLabel(organization.role) : 'New ticket';
  });

  constructor() {
    effect(() => {
      const organizationId = this.organizationId();
      untracked(() => void this.load(organizationId));
    });
    // Following a link closes the drawer and menus.
    effect(() => {
      this.url();
      untracked(() => {
        this.navOpen.set(false);
        this.openMenu.set(null);
      });
    });
  }

  protected linkFor(path: string): string[] {
    const id = this.active.organization()?.id ?? this.organizationId();
    return ['/o', id, ...path.split('/').filter(Boolean)];
  }

  protected toggleCollapsed(): void {
    this.collapsed.update((value) => !value);
    try {
      this.document.defaultView?.localStorage.setItem(COLLAPSED_KEY, this.collapsed() ? '1' : '0');
    } catch {
      // A display preference only: without storage it lasts until reload.
    }
  }

  protected toggleAssistant(): void {
    const opening = !this.assistantOpen();
    this.assistantOpen.set(opening);
    this.openMenu.set(null);
    this.navOpen.set(false);
    const target = opening ? '#vd-assistant-close' : '#vd-assistant-toggle';
    setTimeout(() => this.document.querySelector<HTMLElement>(target)?.focus({ preventScroll: true }));
  }

  protected toggleMenu(menu: Menu): void {
    this.openMenu.update((current) => (current === menu ? null : menu));
  }

  protected setTheme(preference: ThemePreference): void {
    this.theme.set(preference);
  }

  protected async signOut(): Promise<void> {
    this.signingOut.set(true);
    try {
      await this.auth.signOut();
    } finally {
      this.signingOut.set(false);
      await this.router.navigate(['/login']);
    }
  }

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      if (this.openMenu()) {
        this.openMenu.set(null);
      } else if (this.navOpen()) {
        this.navOpen.set(false);
      } else if (this.assistantOpen()) {
        this.toggleAssistant();
      }
      return;
    }
    if (event.metaKey || event.ctrlKey || event.altKey || isTyping(event.target)) {
      return;
    }
    if (event.key === '[') {
      event.preventDefault();
      this.toggleCollapsed();
    } else if (event.key === 'j' || event.key === 'J') {
      event.preventDefault();
      this.toggleAssistant();
    }
  }

  protected onDocumentClick(event: MouseEvent): void {
    if (this.openMenu() && !(event.target as Element | null)?.closest?.('.vd-menu-root')) {
      this.openMenu.set(null);
    }
  }

  private async load(organizationId: string): Promise<void> {
    this.error.set(null);
    try {
      const [organization, organizations] = await Promise.all([
        this.organizationsService.get(organizationId),
        this.organizationsService.list().catch(() => null),
      ]);
      this.active.set(organization);
      this.organizations.set(organizations ?? [organization]);
    } catch (error) {
      const status = statusOf(error);
      if (status === 404 || status === 400) {
        await this.router.navigate(['/organizations'], {
          replaceUrl: true,
          state: { notice: "That organization isn't available to your account." },
        });
      } else if (status !== 401) {
        this.error.set(UNREACHABLE_MESSAGE);
      }
    }
  }

  private readCollapsed(): boolean {
    try {
      return this.document.defaultView?.localStorage.getItem(COLLAPSED_KEY) === '1';
    } catch {
      return false;
    }
  }
}

function isTyping(target: EventTarget | null): boolean {
  const element = target as HTMLElement | null;
  return !!element && (/^(INPUT|TEXTAREA|SELECT)$/.test(element.tagName) || element.isContentEditable);
}
