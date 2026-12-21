import { Injectable, signal } from '@angular/core';

/**
 * The last part of the top bar's path, set by a page that opens one item (the ticket subject,
 * "New ticket"), so the path reads "Inbox / Printer offline". Provided by OrganizationShell; the
 * page clears it when it closes.
 */
@Injectable()
export class ShellCrumb {
  private readonly current = signal<string | null>(null);

  readonly detail = this.current.asReadonly();

  set(detail: string | null): void {
    this.current.set(detail);
  }
}
