export type Unit = 'place' | 'seat';

const WORDS = ['two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten'];
/** More than these are easier to read as a figure. */
export const MOST_IN_WORDS: Record<Unit, number> = { place: 10, seat: 4 };

/** "1 place", "2 seats". */
export const countPlaces = (quantity: number, unit: Unit = 'place'): string =>
  `${quantity} ${quantity === 1 ? unit : `${unit}s`}`;

/** "this place", "these two seats". */
export const thesePlaces = (quantity: number, unit: Unit = 'place'): string => {
  const figure = quantity <= MOST_IN_WORDS[unit] ? WORDS[quantity - 2] : undefined;
  return quantity === 1 ? `this ${unit}` : `these ${figure ?? quantity} ${unit}s`;
};
