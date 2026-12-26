import { Directive, ElementRef, Injector, afterNextRender, inject, input } from '@angular/core';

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

  /**
   * Bind it on every button that sends something. While it is true, clicks are ignored but the
   * focus stays, which the native `disabled` would lose.
   */
  readonly sending = input<boolean>();

  private readonly injector = inject(Injector);
  private waitingForRender = false;

  constructor() {
    // The capture phase runs before any listener of the template, and before the form submits.
    // Enter in an input is covered too: the browser clicks the submit button of the form
    inject<ElementRef<HTMLElement>>(ElementRef).nativeElement.addEventListener(
      'click',
      (event) => this.acceptOnce(event),
      { capture: true },
    );
  }

  private acceptOnce(event: Event): void {
    if (this.sending() || this.waitingForRender) {
      event.preventDefault();
      event.stopImmediatePropagation();
      return;
    }
    if (this.sending() === false) {
      this.ignoreUntilRender();
    }
  }

  /** `sending` changes only with the next render, and a second click can arrive before it. */
  private ignoreUntilRender(): void {
    this.waitingForRender = true;
    afterNextRender(() => (this.waitingForRender = false), { injector: this.injector });
  }
}
