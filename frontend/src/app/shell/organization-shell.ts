import { DOCUMENT } from '@angular/common';
import { Menu, MenuItem, MenuTrigger } from '@angular/aria/menu';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked, viewChild, viewChildren } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';

import { AssistantPanel } from '../assistant/assistant-panel';
import { AuthService } from '../auth/auth.service';
import { AccountOrganization, OrganizationsService, roleLabel } from '../organizations/organizations.service';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { ThemePreference, ThemeService } from '../shared/theme.service';
import { Language, isLanguage } from '../i18n/language';
import { LanguageService } from '../i18n/language.service';
import { ActiveOrganization } from './active-organization';
import { initialsOf, knowledgeLabel, navigationFor, newTicketLabel, ticketsLabel } from './navigation';
import { ShellCrumb } from './shell-crumb';

const COLLAPSED_KEY = 'vd-sidebar-collapsed';
const SECTION_LABELS: Record<string, string> = { members: $localize`Members`, invitations: $localize`Invitations` };
/** Language items carry a prefix, so their values never clash with the theme's. */
const LANGUAGE_ITEM = 'language:';
const TICKETS_SECTION = 'tickets';
const KNOWLEDGE_SECTION = 'knowledge';
/** Below this width the assistant covers the page (the `md` breakpoint of theme.css). */
const NARROW = '(max-width: 760px)';

/**
 * Application Shell (VD-031, VD-S1-10), alternative D as approved in
 * docs/design/shell/direction-approved.md: sidebar on the frame (logo, role-based navigation,
 * account, organization selector at the bottom) that collapses to icons, the work on a raised
 * canvas, and the assistant as a second canvas opened on demand (AssistantPanel, VD-S4-08).
 *
 * The organization comes from the address, but only the server's answer is trusted: an
 * organization the account cannot open answers 404 and the person goes back to the picker.
 * Showing or hiding entries is presentation; the backend authorizes every request.
 */
@Component({
  selector: 'vd-organization-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon, Menu, MenuItem, MenuTrigger, AssistantPanel],
  providers: [ActiveOrganization, ShellCrumb],
  templateUrl: './organization-shell.html',
  host: {
    '(document:keydown)': 'onKeydown($event)',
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
  protected readonly language = inject(LanguageService);
  protected readonly languageItem = LANGUAGE_ITEM;
  protected readonly active = inject(ActiveOrganization);
  protected readonly crumb = inject(ShellCrumb);

  protected readonly organizations = signal<AccountOrganization[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly collapsed = signal(this.readCollapsed());
  protected readonly assistantOpen = signal(false);
  protected readonly navOpen = signal(false);
  /** Account and organization menus (Angular Aria: keyboard, focus and closing, VD-044). */
  private readonly menus = viewChildren(Menu);
  private readonly assistantPanel = viewChild(AssistantPanel);
  protected readonly signingOut = signal(false);

  protected readonly roleLabel = roleLabel;
  protected readonly initialsOf = initialsOf;
  protected readonly themes: { value: ThemePreference; label: string; icon: 'monitor' | 'sun' | 'moon' }[] = [
    { value: 'system', label: $localize`System`, icon: 'monitor' },
    { value: 'light', label: $localize`Light`, icon: 'sun' },
    { value: 'dark', label: $localize`Dark`, icon: 'moon' },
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
    const organization = this.active.organization();
    if (path === TICKETS_SECTION) {
      return organization ? ticketsLabel(organization.role) : $localize`Tickets`;
    }
    if (path === KNOWLEDGE_SECTION) {
      return organization ? knowledgeLabel(organization.role) : $localize`Knowledge`;
    }
    return SECTION_LABELS[path] ?? $localize`Home`;
  });
  /** In the library, those who manage it get its actions in place of "New ticket" (VD-S3-07). */
  protected readonly knowledgeActions = computed(
    () => this.section() === KNOWLEDGE_SECTION && (this.active.capabilities()?.manageKnowledge ?? false),
  );
  protected readonly newTicketLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? newTicketLabel(organization.role) : $localize`New ticket`;
  });

  protected readonly accountLabel = computed(() => $localize`${this.auth.account()?.displayName ?? ''}:name:, account, theme and language`);
  protected readonly organizationLabel = computed(() => {
    const organization = this.active.organization();
    return organization
      ? $localize`${organization.name}:organization:, ${roleLabel(organization.role)}:role:. Switch organization`
      : '';
  });
  protected readonly collapseLabel = computed(() => (this.collapsed() ? $localize`Expand sidebar` : $localize`Collapse sidebar`));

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
        this.closeMenus();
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
    this.closeMenus();
    this.navOpen.set(false);
    // Opening puts the focus in the question box, except on a phone, where the keyboard would
    // cover the panel: there it goes to the close button. Closing gives it back to the button.
    setTimeout(() => {
      if (opening && this.narrow()) {
        this.document.querySelector<HTMLElement>('#vd-assistant-close')?.focus({ preventScroll: true });
      } else if (opening) {
        this.assistantPanel()?.focusBox();
      } else {
        this.document.querySelector<HTMLElement>('#vd-assistant-toggle')?.focus({ preventScroll: true });
      }
    });
  }

  /** On a phone the panel covers the page, so following one of its links closes it to show the page. */
  protected afterAssistantLink(): void {
    if (this.assistantOpen() && this.narrow()) {
      this.assistantOpen.set(false);
    }
  }

  private narrow(): boolean {
    return this.document.defaultView?.matchMedia?.(NARROW).matches ?? false;
  }

  /** A choice in the account menu: a theme, a language (reloads the page, ADR-0012) or signing out. */
  protected chooseAccountItem(value: unknown): void {
    if (value === 'sign-out') {
      void this.signOut();
    } else if (this.themes.some((option) => option.value === value)) {
      this.theme.set(value as ThemePreference);
    } else if (typeof value === 'string' && value.startsWith(LANGUAGE_ITEM)) {
      const language: unknown = value.slice(LANGUAGE_ITEM.length);
      if (isLanguage(language)) {
        this.chooseLanguage(language);
      }
    }
  }

  protected chooseLanguage(language: Language): void {
    this.closeMenus();
    this.language.change(language);
  }

  private closeMenus(): void {
    for (const menu of this.menus()) {
      menu.close();
    }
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
    // An open menu handles its own Escape and stops it, so it never reaches this listener.
    if (event.key === 'Escape') {
      if (this.navOpen()) {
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
          state: { notice: $localize`That organization isn't available to your account.` },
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
