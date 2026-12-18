import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { OrganizationRole, roleLabel } from '../organizations/organizations.service';

/**
 * A role as a small tinted label. The text carries the meaning; the tint only helps scanning a
 * list, so the chip never relies on color alone.
 */
@Component({
  selector: 'vd-role-chip',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { style: 'display: contents' },
  template: `<span class="vd-chip" [attr.data-role]="role()">{{ label() }}</span>`,
})
export class RoleChip {
  readonly role = input.required<OrganizationRole>();
  protected readonly label = computed(() => roleLabel(this.role()));
}
