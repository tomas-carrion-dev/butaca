/** "1 ticket", "2 tickets". */
export const count = (quantity: number, noun: string): string =>
  `${quantity} ${quantity === 1 ? noun : `${noun}s`}`;
