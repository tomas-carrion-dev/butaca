import { Component, signal } from '@angular/core';
import { fireEvent, render, screen } from '@testing-library/angular';
import { Button } from './button';

@Component({
  selector: 'butaca-button-host',
  imports: [Button],
  template: `
    <form (submit)="submit($event)">
      <button butacaButton [sending]="sending()" (click)="clicks.push('pay')">Pay €128.00</button>
    </form>
    <a butacaButton variant="quiet" href="#seats">Choose seats</a>
  `,
})
class ButtonHost {
  readonly sending = signal(false);
  readonly clicks: string[] = [];
  submits = 0;

  submit(event: Event): void {
    event.preventDefault();
    this.submits++;
    this.sending.set(true);
  }
}

describe('Button', () => {
  it('keeps the native role and name of a button and of a link', async () => {
    await render(ButtonHost);

    expect(screen.getByRole('button', { name: 'Pay €128.00' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Choose seats' }).classList).toContain('quiet');
  });

  it('submits once when it is clicked twice', async () => {
    const { fixture } = await render(ButtonHost);
    const button = screen.getByRole('button');

    fireEvent.click(button);
    fixture.detectChanges();
    fireEvent.click(button);

    expect(fixture.componentInstance.submits).toBe(1);
    expect(fixture.componentInstance.clicks).toEqual(['pay']);
  });

  it('submits once when both clicks arrive before the page is updated', async () => {
    const { fixture } = await render(ButtonHost);
    const button = screen.getByRole('button');

    button.click();
    button.click();

    expect(fixture.componentInstance.submits).toBe(1);
  });

  it('accepts another click when the first one sent nothing', async () => {
    const { fixture } = await render(ButtonHost);
    const button = screen.getByRole('button');
    vi.spyOn(fixture.componentInstance, 'submit').mockImplementation((event) =>
      event.preventDefault(),
    );

    button.click();
    await fixture.whenStable();
    button.click();

    expect(fixture.componentInstance.clicks).toEqual(['pay', 'pay']);
  });

  it('counts every click when it does not send anything', async () => {
    const add = vi.fn();
    await render(`<button butacaButton (click)="add()">One more</button>`, {
      imports: [Button],
      componentProperties: { add },
    });

    screen.getByRole('button').click();
    screen.getByRole('button').click();

    expect(add).toHaveBeenCalledTimes(2);
  });

  it('says that it is unavailable while sending, without losing the focus', async () => {
    const { fixture } = await render(ButtonHost);
    const button = screen.getByRole('button');
    button.focus();

    fireEvent.click(button);
    fixture.detectChanges();

    expect(button.getAttribute('aria-disabled')).toBe('true');
    expect(button.hasAttribute('disabled')).toBe(false);
    expect(document.activeElement).toBe(button);
  });

  it('works again when the sending ends', async () => {
    const { fixture } = await render(ButtonHost);
    const button = screen.getByRole('button');
    fireEvent.click(button);
    fixture.componentInstance.sending.set(false);
    fixture.detectChanges();
    expect(button.hasAttribute('aria-disabled')).toBe(false);

    fireEvent.click(button);

    expect(fixture.componentInstance.submits).toBe(2);
  });
});
