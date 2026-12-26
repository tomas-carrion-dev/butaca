import { samePlaces } from './attendees';
import { seats } from './testing';

describe('samePlaces', () => {
  it.each([
    [seats('E', 12, 13), true],
    [seats('E', 13, 12), false],
    [[], false],
  ])('compares the seats in both directions (%#)', (others, same) => {
    const one = { quantity: 2, seats: seats('E', 12, 13) };
    const other = { quantity: 2, seats: others };

    expect([samePlaces(one, other), samePlaces(other, one)]).toEqual([same, same]);
  });
});
