import {
  applyEach,
  disabled,
  maxLength,
  readonly,
  SchemaFn,
  validate,
  validateTree,
} from '@angular/forms/signals';
import type { HoldDetails } from '../../core/api/butaca-v1';
import { seatsName } from './seat-map/seat-words';

export interface Attendee {
  /** From 1, in the order of the hold. */
  readonly place: number;
  /** "place 1", or "row E, seat 12". Two rows can have the same number, so the row is always said. */
  readonly where: string;
  readonly missing: string;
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

type PlacesToPay = Pick<HoldDetails, 'quantity' | 'seats'>;

const MAX_NAME_LENGTH = 200;

/** One attendee for each place of the hold, in its order: the server matches them by position. */
export const emptyPayment = ({ quantity, seats }: PlacesToPay): Payment => ({
  attendees: Array.from({ length: quantity }, (_, index) => {
    const seat = seats.at(index);
    const where = seat ? seatsName([seat]) : `place ${index + 1}`;
    const missing = seat ? `Enter the name of the person in ${where}.` : 'Enter a name.';
    return { place: index + 1, where, missing, name: '' };
  }),
  card: TEST_CARDS[0].token,
});

/** A check of the hold brings the same places again, and it must not empty the names. */
export const samePlaces = (one: PlacesToPay, other: PlacesToPay): boolean =>
  one.quantity === other.quantity &&
  one.seats.length === other.seats.length &&
  one.seats.every(({ seatId }, index) => seatId === other.seats.at(index)?.seatId);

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
      validate(attendee.name, ({ value, valueOf }) =>
        tidy(value()) ? undefined : { kind: 'required', message: valueOf(attendee.missing) },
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
              message: `${tidy(value()[first].name)} already has ${value()[first].where}. Enter someone else.`,
              fieldTree: fieldTree[index].name,
            }
          : [];
      }),
    );
  };
}
