import { Component, ElementRef, input, output, viewChild } from '@angular/core';

/**
 * A question that blocks the page. The browser keeps the focus inside, closes it with Escape and
 * returns the focus. The first button in `actions` gets the focus: put the safe one first.
 */
@Component({
  selector: 'butaca-dialog',
  styleUrl: './dialog.css',
  template: `
    <dialog
      #dialog
      [class.mine]="tone() === 'mine'"
      [attr.aria-labelledby]="dialogId() + '-heading'"
      [attr.aria-describedby]="dialogId() + '-text'"
      (close)="close()"
    >
      <div class="question">
        <h2 [id]="dialogId() + '-heading'">{{ heading() }}</h2>
        <div [id]="dialogId() + '-text'"><ng-content /></div>
      </div>
      <form method="dialog" class="actions"><ng-content select="[actions]" /></form>
    </dialog>
  `,
})
export class Dialog {
  readonly dialogId = input.required<string>();
  readonly heading = input.required<string>();

  /** `mine` when the question is about places that the buyer holds or owns. */
  readonly tone = input<'paper' | 'mine'>('paper');

  /** The `value` of the button that closed it, or an empty text after Escape. */
  readonly closed = output<string>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  open(): void {
    const dialog = this.dialog().nativeElement;
    // Escape does not clear the answer of the previous time
    dialog.returnValue = '';
    dialog.showModal();
  }

  protected close(): void {
    this.closed.emit(this.dialog().nativeElement.returnValue);
  }
}
