import { Component, Directive, computed, contentChild, inject, input } from '@angular/core';
import { FormField } from '@angular/forms/signals';

/** Label, help and error of one native control bound with Signal Forms. */
@Component({
  selector: 'butaca-field',
  styleUrl: './field.css',
  template: `
    <label [for]="controlId()">{{ label() }}</label>
    @if (hint()) {
      <p class="hint" [id]="hintId()">{{ hint() }}</p>
    }
    <ng-content />
    <div aria-live="polite">
      @if (error(); as message) {
        <p class="error" [id]="errorId()">
          <svg viewBox="0 0 20 20" aria-hidden="true">
            <path fill-rule="evenodd" d="M10 1 20 19H0ZM9 7v6h2V7ZM9 14.5v2h2v-2Z" />
          </svg>
          {{ message }}
        </p>
      }
    </div>
  `,
})
export class Field {
  readonly controlId = input.required<string>();
  readonly label = input.required<string>();
  readonly hint = input<string>();

  private readonly control = contentChild.required(FormField);

  /** Waits until the buyer leaves the control or tries to submit. */
  readonly error = computed(() => {
    const control = this.control();
    return control.state().touched()
      ? control.errors().find((error) => error.message)?.message
      : undefined;
  });

  protected readonly hintId = computed(() => `${this.controlId()}-hint`);
  protected readonly errorId = computed(() => `${this.controlId()}-error`);

  readonly describedBy = computed(() => {
    const ids = [this.hint() && this.hintId(), this.error() && this.errorId()];
    return ids.filter(Boolean).join(' ') || null;
  });
}

/** Connects the native input inside a `butaca-field` with its texts. */
@Directive({
  selector: 'input[butacaInput]',
  host: {
    class: 'butaca-input',
    '[id]': 'field.controlId()',
    '[attr.aria-describedby]': 'field.describedBy()',
    '[attr.aria-invalid]': 'field.error() ? true : null',
  },
})
export class Input {
  protected readonly field = inject(Field);
}
