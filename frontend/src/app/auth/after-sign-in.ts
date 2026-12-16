import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';

import { OrganizationsService } from '../organizations/organizations.service';

/** Only paths inside this app: never another origin (open redirect) or a scheme-relative URL. */
export function safeReturnUrl(value: string | null | undefined): string | null {
  if (!value || !value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) {
    return null;
  }
  return value;
}

/** Where to go once signed in: the requested page, the only organization, or the picker. */
@Injectable({ providedIn: 'root' })
export class AfterSignIn {
  private readonly router = inject(Router);
  private readonly organizations = inject(OrganizationsService);

  async navigate(returnUrl?: string | null): Promise<void> {
    const target = safeReturnUrl(returnUrl);
    if (target) {
      await this.router.navigateByUrl(target, { replaceUrl: true });
      return;
    }
    const organizations = await this.organizations.list().catch(() => []);
    if (organizations.length === 1) {
      await this.router.navigate(['/o', organizations[0].id], { replaceUrl: true });
    } else {
      await this.router.navigate(['/organizations'], { replaceUrl: true });
    }
  }
}
