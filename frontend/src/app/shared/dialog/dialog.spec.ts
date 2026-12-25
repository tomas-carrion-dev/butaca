import { Component } from '@angular/core';
import { fireEvent, render, screen } from '@testing-library/angular';
import { Button } from '../button/button';
import { Dialog } from './dialog';

@Component({
  selector: 'butaca-dialog-host',
  imports: [Button, Dialog],
  template: `
    <button (click)="dialog.open()">Give up these seats</button>
    <butaca-dialog
      #dialog
      dialogId="give-up"
      heading="Give up row E, seats 12 and 13?"
      tone="mine"
      (closed)="answers.push($event)"
    >
      <p>They go back on sale at once.</p>
      <ng-container actions>
        <button butacaButton value="keep">Keep my seats</button>
        <button butacaButton variant="quiet" value="give-up">Give them up</button>
      </ng-container>
    </butaca-dialog>
  `,
})
class DialogHost {
  readonly answers: string[] = [];
}

const dialog = () => document.querySelector('dialog')!;

// jsdom does not implement the modal. The focus and the Escape key belong to the browser
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
  };
});

afterEach(() => {
  Reflect.deleteProperty(HTMLDialogElement.prototype, 'showModal');
});

const closeWith = (value: string) => {
  dialog().returnValue = value;
  dialog().open = false;
  fireEvent(dialog(), new Event('close'));
};

describe('Dialog', () => {
  it('opens as a modal that says the question and its consequences', async () => {
    const { fixture } = await render(DialogHost);
    const showModal = vi.spyOn(HTMLDialogElement.prototype, 'showModal');
    expect(screen.queryByRole('dialog')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Give up these seats' }));
    fixture.detectChanges();

    expect(showModal).toHaveBeenCalledOnce();
    expect(
      screen.getByRole('dialog', {
        name: 'Give up row E, seats 12 and 13?',
        description: 'They go back on sale at once.',
      }),
    ).toBeTruthy();
  });

  it('closes with its own buttons, the safe one first', async () => {
    await render(DialogHost);
    fireEvent.click(screen.getByRole('button', { name: 'Give up these seats' }));

    const buttons = [...dialog().querySelectorAll('button')];

    expect(buttons.map((button) => button.value)).toEqual(['keep', 'give-up']);
    expect(buttons.every((button) => button.form?.getAttribute('method') === 'dialog')).toBe(true);
  });

  it('reports the answer, and forgets it when Escape closes the next time', async () => {
    const { fixture } = await render(DialogHost);
    const opener = screen.getByRole('button', { name: 'Give up these seats' });

    fireEvent.click(opener);
    closeWith('give-up');
    fireEvent.click(opener);
    // Escape keeps the return value that open() left
    closeWith(dialog().returnValue);

    expect(fixture.componentInstance.answers).toEqual(['give-up', '']);
  });
});
