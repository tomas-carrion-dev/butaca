import { PricePipe } from './price-pipe';

describe('PricePipe', () => {
  it.each([
    ['EUR', 2400, '€24.00'],
    ['EUR', 5, '€0.05'],
    ['JPY', 2400, '¥2,400'],
  ])('writes the minor units of %s', (currency, minorUnits, expected) => {
    expect(new PricePipe().transform({ currency, minorUnits })).toBe(expected);
  });
});
