const WORDS = ['two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten'];

/** "1 place", "2 places". */
export const countPlaces = (quantity: number): string =>
  `${quantity} ${quantity === 1 ? 'place' : 'places'}`;

/** "this place", "these two places". */
export const thesePlaces = (quantity: number): string =>
  quantity === 1 ? 'this place' : `these ${WORDS[quantity - 2] ?? quantity} places`;
