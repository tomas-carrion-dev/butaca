import { Component, signal } from '@angular/core';
import { form, FormField, maxLength, required, validate } from '@angular/forms/signals';
import { fireEvent, render, screen } from '@testing-library/angular';
import { Field, Input } from './field';

@Component({
  selector: 'butaca-field-host',
  imports: [Field, FormField, Input],
  template: `
    <butaca-field controlId="attendee" label="Name of the person in seat 12" [hint]="hint()">
      <input butacaInput [formField]="attendee.name" />
    </butaca-field>
  `,
})
class FieldHost {
  readonly hint = signal<string | undefined>(undefined);
  readonly model = signal({ name: '' });
  readonly attendee = form(this.model, (path) => {
    // A rule that forgot its message does not hide the next one
    validate(path.name, ({ value }) => (value() ? undefined : { kind: 'silent' }));
    required(path.name, { message: 'Enter a name.' });
    maxLength(path.name, 200, { message: 'Use 200 characters or fewer.' });
  });
}

const input = () => screen.getByRole<HTMLInputElement>('textbox');

/** The texts that a screen reader reads after the name of the control. */
const description = () =>
  (input().getAttribute('aria-describedby') ?? '')
    .split(' ')
    .filter(Boolean)
    .map((id) => document.getElementById(id)?.textContent.trim());

describe('Field', () => {
  it('names the control with its label and writes to the form', async () => {
    const { fixture } = await render(FieldHost);

    fireEvent.input(input(), { target: { value: 'Lucía Ferrer' } });

    expect(screen.getByLabelText('Name of the person in seat 12')).toBe(input());
    expect(fixture.componentInstance.model().name).toBe('Lucía Ferrer');
  });

  it('shows no error before the buyer leaves the control', async () => {
    await render(FieldHost);

    expect(input().hasAttribute('aria-invalid')).toBe(false);
    expect(description()).toEqual([]);
  });

  it('describes the control with the help and the error', async () => {
    const { fixture } = await render(FieldHost);
    fixture.componentInstance.hint.set('As on their document');

    fireEvent.blur(input());
    fixture.detectChanges();

    expect(input().getAttribute('aria-invalid')).toBe('true');
    expect(description()).toEqual(['As on their document', 'Enter a name.']);
  });

  it('announces the error, because the focus is already somewhere else', async () => {
    const { fixture } = await render(FieldHost);

    fireEvent.blur(input());
    fixture.detectChanges();

    expect(screen.getByText('Enter a name.').closest('[aria-live="polite"]')).toBeTruthy();
  });

  it('changes the error, and removes it when the value is valid', async () => {
    const { fixture } = await render(FieldHost);
    fireEvent.blur(input());

    fixture.componentInstance.model.set({ name: 'x'.repeat(201) });
    fixture.detectChanges();
    expect(description()).toEqual(['Use 200 characters or fewer.']);

    fixture.componentInstance.model.set({ name: 'Lucía Ferrer' });
    fixture.detectChanges();
    expect(input().hasAttribute('aria-invalid')).toBe(false);
    expect(description()).toEqual([]);
  });
});
