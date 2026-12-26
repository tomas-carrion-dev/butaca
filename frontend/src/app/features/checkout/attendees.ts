import {
  applyEach,
  disabled,
  maxLength,
  readonly,
  SchemaFn,
  validate,
  validateTree,
} from '@angular/forms/signals';

export interface Attendee {
  /** From 1, in the order of the hold. */
  readonly place: number;
  readonly name: string;
}

export const TEST_CARDS = [
  { token: 'tok_ok', result: 'Approved' },
  { token: 'tok_authorize_decline', result: 'Declined by the bank' },
  { token: 'tok_authorize_late', result: 'The bank answers late' },
  { token: 'tok_capture_decline', result: 'Approved, but the charge fails' },
] as const;

export interface Payment {
  readonly attendees: readonly Attendee[];
  readonly card: string;
}

const MAX_NAME_LENGTH = 200;

export const emptyPayment = (quantity: number): Payment => ({
  attendees: Array.from({ length: quantity }, (_, index) => ({ place: index + 1, name: '' })),
  card: TEST_CARDS[0].token,
});

/** Without the spaces that nobody sees. */
export const tidy = (name: string): string => name.trim().replace(/\s+/g, ' ');

const sameName = (one: string, other: string) =>
  tidy(one).normalize().toLowerCase() === tidy(other).normalize().toLowerCase();

/** @param locked while the same payment can still be on its way, nothing in it can change */
export function paymentRules(locked: () => boolean): SchemaFn<Payment> {
  return (path) => {
    readonly(path.attendees, locked);
    disabled(path.card, locked);
    applyEach(path.attendees, (attendee) => {
      validate(attendee.name, ({ value }) =>
        tidy(value()) ? undefined : { kind: 'required', message: 'Enter a name.' },
      );
      maxLength(attendee.name, MAX_NAME_LENGTH, {
        message: `Use ${MAX_NAME_LENGTH} characters or fewer.`,
      });
    });
    validateTree(path.attendees, ({ value, fieldTree }) =>
      value().flatMap(({ name }, index) => {
        const first = value().findIndex((other) => sameName(other.name, name));
        return tidy(name) && first < index
          ? {
              kind: 'repeated',
              message: `${tidy(value()[first].name)} already has place ${value()[first].place}. Enter someone else.`,
              fieldTree: fieldTree[index].name,
            }
          : [];
      }),
    );
  };
}
