import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { PRIORITY_LABELS, STATUS_LABELS } from './ticket-rules';
import { TicketPriority, TicketStatus } from './tickets.service';

/** A status as a tinted badge. The word carries the meaning; the tint only helps scanning. */
@Component({
  selector: 'vd-ticket-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { style: 'display: contents' },
  template: `<span class="vd-badge vd-status" [attr.data-status]="status()">{{ label() }}</span>`,
})
export class TicketStatusBadge {
  readonly status = input.required<TicketStatus>();
  protected readonly label = computed(() => STATUS_LABELS[this.status()]);
}

/** A priority as one to three bars and its name. */
@Component({
  selector: 'vd-ticket-priority',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { style: 'display: contents' },
  template: `
    <span class="vd-priority" [attr.data-priority]="priority()">
      <svg width="13" height="12" viewBox="0 0 13 12" fill="currentColor" aria-hidden="true" focusable="false">
        @for (bar of bars; track bar) {
          <rect [attr.x]="bar * 5" [attr.y]="8 - bar * 3" width="3" [attr.height]="4 + bar * 3" rx="1" [attr.opacity]="bar < level() ? null : 0.25" />
        }
      </svg>
      {{ label() }}
    </span>
  `,
})
export class TicketPriorityLabel {
  readonly priority = input.required<TicketPriority>();
  protected readonly bars = [0, 1, 2];
  protected readonly level = computed(() => ({ LOW: 1, MEDIUM: 2, HIGH: 3 })[this.priority()]);
  protected readonly label = computed(() => PRIORITY_LABELS[this.priority()]);
}
