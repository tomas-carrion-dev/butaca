import { Component, computed, input } from '@angular/core';

type Kind = 'info' | 'success' | 'error';

const NAMES: Record<Kind, string> = { info: 'Note', success: 'Done', error: 'Error' };

/** A result or a warning. The name and the shape of the icon tell the kinds apart. */
@Component({
  selector: 'butaca-message',
  styleUrl: './message.css',
  host: {
    '[attr.data-kind]': 'kind()',
    '[attr.role]': "kind() === 'error' ? 'alert' : 'status'",
  },
  template: `
    <svg viewBox="0 0 20 20" aria-hidden="true">
      @switch (kind()) {
        @case ('info') {
          <path fill-rule="evenodd" d="M0 0h20v20H0ZM9 4v2h2V4ZM9 8v8h2V8Z" />
        }
        @case ('success') {
          <path d="m7 17-7-7 2.5-2.5L7 12 17.5 2 20 4.5Z" />
        }
        @case ('error') {
          <path fill-rule="evenodd" d="M10 1 20 19H0ZM9 7v6h2V7ZM9 14.5v2h2v-2Z" />
        }
      }
    </svg>
    <div>
      <strong>{{ name() }}:</strong>&ngsp;
      <ng-content />
    </div>
  `,
})
export class Message {
  readonly kind = input.required<Kind>();
  protected readonly name = computed(() => NAMES[this.kind()]);
}
