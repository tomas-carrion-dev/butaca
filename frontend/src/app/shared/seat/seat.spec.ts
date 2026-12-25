import { render, screen } from '@testing-library/angular';
import { Seat } from './seat';

describe('Seat', () => {
  it('says the row and the number with their names', async () => {
    await render(`<butaca-seat row="E" [number]="12" />`, { imports: [Seat] });

    const pairs = screen
      .getAllByRole('term')
      .map((term) => [term.textContent, term.nextElementSibling?.textContent]);
    expect(pairs).toEqual([
      ['Row', 'E'],
      ['Seat', '12'],
    ]);
  });
});
