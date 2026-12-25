import { render, screen } from '@testing-library/angular';
import { TicketCard } from './ticket-card';

describe('TicketCard', () => {
  it('reads what you get before what you pay, in any order of the content', async () => {
    const { container } = await render(
      `<butaca-ticket-card><p stub>From €24.00</p><h2>Eleven Doors</h2></butaca-ticket-card>`,
      { imports: [TicketCard] },
    );

    expect(container.textContent).toBe('Eleven DoorsFrom €24.00');
  });

  it('keeps the text of the stub when it is sold out, so the shape is not the only signal', async () => {
    await render(
      `<butaca-ticket-card state="sold-out"><strong stub>Sold out</strong></butaca-ticket-card>`,
      { imports: [TicketCard] },
    );

    const card = screen.getByText('Sold out').closest<HTMLElement>('butaca-ticket-card');
    expect(card?.dataset).toMatchObject({ state: 'sold-out' });
  });
});
