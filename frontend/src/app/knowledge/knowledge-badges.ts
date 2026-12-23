import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { Icon } from '../shared/icon';
import { INDEXING, PUBLICATION_LABELS, VISIBILITY } from './knowledge-rules';
import { DocumentType, DocumentVisibility, IndexingStatus, PublicationStatus } from './knowledge.service';

/** The type of a document as a small tile: lines of text for an article, a red sheet for a PDF. */
@Component({
  selector: 'vd-doc-icon',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  host: { class: 'contents' },
  template: `
    <span class="vd-doc-icon" [attr.data-type]="type()" [attr.data-size]="size()" aria-hidden="true">
      <vd-icon [name]="type() === 'PDF' ? 'file' : 'file-text'" [size]="size() === 'lg' ? 20 : 16" />
      @if (type() === 'PDF' && size() !== 'sm') {
        <b>PDF</b>
      }
    </span>
  `,
})
export class DocumentTypeIcon {
  readonly type = input.required<DocumentType>();
  readonly size = input<'sm' | 'md' | 'lg'>('md');
}

/** Who can read a document, with its icon; the word carries the meaning. */
@Component({
  selector: 'vd-doc-visibility',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  host: { class: 'contents' },
  template: `
    <span class="vd-doc-visibility">
      <vd-icon [name]="info().icon" [size]="14" />{{ long() ? info().long : info().short }}
    </span>
  `,
})
export class DocumentVisibilityTag {
  readonly visibility = input.required<DocumentVisibility>();
  readonly long = input(false);
  protected readonly info = computed(() => VISIBILITY[this.visibility()]);
}

/** Draft or published, as a tinted badge. */
@Component({
  selector: 'vd-doc-publication',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'contents' },
  template: `<span class="vd-badge vd-publication" [attr.data-status]="status()">{{ label() }}</span>`,
})
export class DocumentPublicationBadge {
  readonly status = input.required<PublicationStatus>();
  protected readonly label = computed(() => PUBLICATION_LABELS[this.status()]);
}

/** The indexing status as a dot and a word; the dot of a document being indexed pulses. */
@Component({
  selector: 'vd-doc-indexing',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'contents' },
  template: `<span class="vd-indexing" [attr.data-status]="status()">{{ long() ? info().long : info().label }}</span>`,
})
export class DocumentIndexingStatus {
  readonly status = input.required<IndexingStatus>();
  readonly long = input(false);
  protected readonly info = computed(() => INDEXING[this.status()]);
}
