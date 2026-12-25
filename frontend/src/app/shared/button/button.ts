import { Directive, ElementRef, inject, input } from '@angular/core';

/** Look and sending state of a native button or link. Its styles are in button.css. */
@Directive({
  selector: 'button[butacaButton], a[butacaButton]',
  host: {
    class: 'butaca-button',
    '[class.quiet]': "variant() === 'quiet'",
    '[attr.aria-disabled]': 'sending() || null',
  },
})
export class Button {
  readonly variant = input<'primary' | 'quiet'>('primary');

  /** Ignores clicks but keeps the focus, which the native `disabled` would lose. */
  readonly sending = input(false);

  constructor() {
    // The capture phase runs before any listener of the template, and before the form submits.
    // Enter in an input is covered too: the browser clicks the submit button of the form
    inject<ElementRef<HTMLElement>>(ElementRef).nativeElement.addEventListener(
      'click',
      (event) => this.ignoreWhileSending(event),
      { capture: true },
    );
  }

  private ignoreWhileSending(event: Event): void {
    if (this.sending()) {
      event.preventDefault();
      event.stopImmediatePropagation();
    }
  }
}
