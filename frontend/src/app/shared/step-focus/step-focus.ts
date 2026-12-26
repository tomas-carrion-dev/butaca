import { afterNextRender, Directive, ElementRef, inject } from '@angular/core';

/**
 * Moves the focus to what a new step says first. Only when the control that had it is gone, so it
 * never takes it from the buyer.
 */
@Directive({
  selector: '[butacaStepFocus]',
  host: { tabindex: '-1' },
})
export class StepFocus {
  constructor() {
    const { nativeElement } = inject<ElementRef<HTMLElement>>(ElementRef);
    afterNextRender(() => {
      if (document.activeElement === null || document.activeElement === document.body) {
        nativeElement.focus();
      }
    });
  }
}
