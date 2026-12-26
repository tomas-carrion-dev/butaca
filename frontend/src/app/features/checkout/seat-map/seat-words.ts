export interface PlacedSeat {
  readonly seatId: string;
  readonly row: string;
  readonly number: number;
}

export const capitalized = (text: string): string => `${text[0].toUpperCase()}${text.slice(1)}`;

/** "row E, seats 12 and 13, and row F, seat 3". The seats of one row come together. */
export function seatsName(seats: readonly PlacedSeat[]): string {
  const rows = new Map<string, number[]>();
  for (const { row, number } of seats) {
    rows.set(row, [...(rows.get(row) ?? []), number]);
  }
  const names = [...rows].map(
    ([row, numbers]) =>
      `row ${row}, ${numbers.length === 1 ? 'seat' : 'seats'} ${joined(numbers.map(String), ' and ')}`,
  );
  return joined(names, ', and ');
}

const joined = (parts: readonly string[], last: string): string =>
  parts.length < 2 ? parts.join('') : `${parts.slice(0, -1).join(', ')}${last}${parts.at(-1)}`;
