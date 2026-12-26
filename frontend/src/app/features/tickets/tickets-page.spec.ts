import { Title } from '@angular/platform-browser';
import { TestBed } from '@angular/core/testing';
import { screen, within } from '@testing-library/angular';
import { decodeQR } from 'qr/decode.js';
import { TicketsPage } from './tickets-page';
import {
  answer,
  aTicket,
  credentialOf,
  logIn,
  openPage,
  press,
  refuse,
  requestTo,
  text,
  TICKETS,
  verifyRequests,
} from './testing';

// As long as a real one
const codeOf = (person: string) =>
  `BT1.${person.padEnd(27, '-')}.${'Zx9_'.repeat(11)}`.slice(0, 75);

const LIBRARY = vi.hoisted(() => ({ fails: false }));
vi.mock('qr', async (original) => {
  const qr = await original<typeof import('qr')>();
  return {
    ...qr,
    encodeQR: (...args: Parameters<typeof qr.encodeQR>) => {
      if (LIBRARY.fails) {
        throw new Error('The library did not load');
      }
      return qr.encodeQR(...args);
    },
  };
});

const lucia = aTicket({ ticketId: 'lucia', attendeeName: 'Lucía Ferrer' });
const mateo = aTicket({
  ticketId: 'mateo',
  attendeeName: 'Mateo Rey',
  sectionName: 'Circle',
  orderId: 'order-2',
  seat: { row: 'E', number: 12 },
});

/** The card of one person. */
const card = (person: string) =>
  within(screen.getByText(person).closest<HTMLElement>('butaca-ticket-card')!);
const toggle = (person: string, name: string) => card(person).getByRole('button', { name }).click();

async function openList(...items: object[]): Promise<void> {
  await openPage(TicketsPage);
  await answer(TICKETS, { items });
  await screen.findByText(/^\s*\d+ tickets?\s*$/);
}

/** Paints the `path` of the page, four pixels for each module, and reads it as the door would. */
function readDrawing(drawing: Element): string {
  const modules = Number(drawing.getAttribute('viewBox')!.split(' ')[3]);
  const side = modules * 4;
  const data = new Uint8Array(side * side * 4).fill(255);
  const path = drawing.querySelector('path')!.getAttribute('d')!;
  for (const [, x, y] of path.matchAll(/M(\d+) (\d+)h1v1h-1z/g)) {
    for (let pixel = 0; pixel < 16; pixel++) {
      const column = Number(x) * 4 + (pixel % 4);
      const row = Number(y) * 4 + Math.floor(pixel / 4);
      data.fill(0, (row * side + column) * 4, (row * side + column) * 4 + 3);
    }
  }
  return decodeQR({ width: side, height: side, data });
}

describe('TicketsPage', () => {
  beforeEach(() => {
    LIBRARY.fails = false;
  });

  afterEach(verifyRequests);

  it('says the show once for each purchase, and the place of each person', async () => {
    await openPage(TicketsPage);
    expect(text()).toContain('Loading your tickets');
    await answer(TICKETS, {
      items: [mateo, lucia, aTicket({ ticketId: 'ana', attendeeName: 'Ana Gil' })],
    });

    await screen.findByText('3 tickets');
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(2);
    expect(text()).toMatch(/Saturday 30 January 2027, 21:00 GMT/);
    expect(text()).toContain('Palacio del Puerto, Circle');
    expect(card('Mateo Rey').getByText('E')).toBeTruthy();
    expect(card('Mateo Rey').getByText('12')).toBeTruthy();
    expect(card('Lucía Ferrer').getByText('Standing, no assigned place')).toBeTruthy();
    expect(screen.queryByRole('button', { name: /more/ })).toBeNull();
    const purchases = screen.getByRole('link', { name: 'Your purchases' });
    expect(purchases.getAttribute('href')).toBe('/orders');
  });

  it('keeps together a purchase that is split between two pages', async () => {
    await openPage(TicketsPage);
    await answer(TICKETS, { items: [mateo, lucia], nextCursor: 'page-2' });
    await screen.findByText('First 2 tickets');

    await press('Show more tickets');
    await answer(`${TICKETS}?cursor=page-2`, {
      items: [aTicket({ ticketId: 'ana', attendeeName: 'Ana Gil' })],
    });

    await screen.findByText('3 tickets');
    expect(screen.getAllByRole('heading', { level: 2 })).toHaveLength(2);
    const purchase = screen.getByText('Ana Gil').closest('section');
    expect(purchase).toBe(screen.getByText('Lucía Ferrer').closest('section'));
  });

  it('does not offer the code of a ticket already used', async () => {
    await openList(aTicket({ status: 'USED' }));

    expect(screen.getByText('Already used')).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('leads to the shows when there are no tickets', async () => {
    await openPage(TicketsPage);
    await answer(TICKETS, { items: [] });

    expect(await screen.findByText('You do not have tickets yet')).toBeTruthy();
    const shows = screen.getByRole('link', { name: 'See all the shows' });
    expect(shows.getAttribute('href')).toBe('/');
  });

  it('tries again when the list does not load', async () => {
    await openPage(TicketsPage);
    await refuse(TICKETS, 0);
    expect((await screen.findByRole('alert')).textContent).toContain('could not load your tickets');

    await press('Try again');
    await answer(TICKETS, { items: [lucia] });

    await screen.findByText('1 ticket');
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('keeps the tickets when the next page fails, and tries again', async () => {
    await openPage(TicketsPage);
    await answer(TICKETS, { items: [lucia], nextCursor: 'page-2' });
    await press('Show more tickets');
    await refuse(`${TICKETS}?cursor=page-2`, 503);
    expect((await screen.findByRole('alert')).textContent).toContain('could not load more tickets');
    expect(screen.getByText('Lucía Ferrer')).toBeTruthy();

    await press('Try again');
    await answer(`${TICKETS}?cursor=page-2`, { items: [mateo] });

    await screen.findByText('2 tickets');
  });

  it('offers to log in again when the session ended', async () => {
    await openPage(TicketsPage);
    await refuse(TICKETS, 401);
    await screen.findByRole('heading', { name: 'Your session ended' });

    await press('Log in');

    expect(logIn).toHaveBeenCalled();
  });

  describe('the code', () => {
    it.each([
      [lucia, 'QR code of Lucía Ferrer, standing in Floor'],
      [mateo, 'QR code of Mateo Rey, row E, seat 12'],
    ])(
      'is drawn so that a reader understands it, with a text alternative',
      async (ticket, name) => {
        const code = codeOf(ticket.ticketId);
        await openList(ticket);
        toggle(ticket.attendeeName, 'Show code');
        expect(await screen.findByText('Loading the code')).toBeTruthy();
        await answer(credentialOf(ticket.ticketId), { content: code });

        const drawing = await screen.findByRole('img', { name });

        expect(readDrawing(drawing)).toBe(code);
        expect(screen.getByText('Code as text')).toBeTruthy();
        expect(screen.getByText(code)).toBeTruthy();
      },
    );

    it('is only in the page, and only while it is open', async () => {
      const code = codeOf('lucia');
      const consoles = (['log', 'info', 'warn', 'error', 'debug'] as const).map((level) =>
        vi.spyOn(console, level),
      );
      const stored = vi.spyOn(Storage.prototype, 'setItem');
      onTestFinished(() => void vi.restoreAllMocks());
      await openList(lucia);
      toggle('Lucía Ferrer', 'Show code');
      await answer(credentialOf('lucia'), { content: code });
      const drawing = await screen.findByRole('img');

      const places = [
        TestBed.inject(Title).getTitle(),
        window.location.href,
        drawing.getAttribute('aria-label'),
        JSON.stringify([localStorage, sessionStorage]),
        ...[...document.querySelectorAll('*')].flatMap((element) =>
          [...element.attributes].map(({ value }) => value),
        ),
      ];
      expect(places.join(' ')).not.toContain(code);
      expect(stored).not.toHaveBeenCalled();
      consoles.forEach((level) => expect(level).not.toHaveBeenCalled());

      toggle('Lucía Ferrer', 'Hide code');

      await vi.waitFor(() => expect(screen.queryByRole('img')).toBeNull());
      expect(document.documentElement.outerHTML).not.toContain(code);
      // Nothing kept it: opening it again asks the server again
      toggle('Lucía Ferrer', 'Show code');
      await requestTo(credentialOf('lucia'));
      expect(document.documentElement.outerHTML).not.toContain(code);
    });

    it('closes when another one opens', async () => {
      await openList(mateo, lucia);
      toggle('Lucía Ferrer', 'Show code');
      await answer(credentialOf('lucia'), { content: codeOf('lucia') });
      await screen.findByRole('img');

      toggle('Mateo Rey', 'Show code');
      await answer(credentialOf('mateo'), { content: codeOf('mateo') });

      await screen.findByRole('img', { name: /Mateo Rey/ });
      expect(screen.getAllByRole('img')).toHaveLength(1);
      expect(screen.getAllByRole('button', { expanded: true })).toHaveLength(1);
      expect(card('Lucía Ferrer').getByRole('button', { expanded: false })).toBeTruthy();
    });

    it('never appears in another ticket when the answers arrive out of order', async () => {
      await openList(mateo, lucia);
      toggle('Lucía Ferrer', 'Show code');
      const late = await requestTo(credentialOf('lucia'));
      toggle('Mateo Rey', 'Show code');
      await answer(credentialOf('mateo'), { content: codeOf('mateo') });
      await screen.findByRole('img');

      if (!late.cancelled) {
        late.flush({ content: codeOf('lucia') });
        // Long enough for a late code to be drawn
        await expect(
          vi.waitFor(() => expect(text()).toContain(codeOf('lucia')), { timeout: 200 }),
        ).rejects.toThrow();
      }

      expect(readDrawing(screen.getByRole('img', { name: /Mateo Rey/ }))).toBe(codeOf('mateo'));
    });

    it('explains that a ticket left the account, and loads the list again', async () => {
      await openList(mateo, lucia);
      toggle('Lucía Ferrer', 'Show code');
      await refuse(credentialOf('lucia'), 404);
      expect((await screen.findByRole('alert')).textContent).toContain('no longer in your account');

      await press('Load the list again');

      expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }));
      await answer(TICKETS, { items: [mateo] });
      await screen.findByText('1 ticket');
      expect(screen.queryByText('Lucía Ferrer')).toBeNull();
      expect(screen.queryByRole('button', { expanded: true })).toBeNull();
    });

    it('tries again when it does not load', async () => {
      await openList(lucia);
      toggle('Lucía Ferrer', 'Show code');
      await refuse(credentialOf('lucia'), 0);
      expect((await screen.findByRole('alert')).textContent).toContain('could not load the code');

      await press('Try again');
      await answer(credentialOf('lucia'), { content: codeOf('lucia') });

      await screen.findByRole('img');
    });

    it('is still there as text when it cannot be drawn, and tries again', async () => {
      LIBRARY.fails = true;
      await openList(lucia);
      toggle('Lucía Ferrer', 'Show code');
      await answer(credentialOf('lucia'), { content: codeOf('lucia') });
      const alert = await screen.findByRole('alert');
      expect(alert.textContent).toContain('could not draw the code');
      expect(alert.textContent).not.toContain(codeOf('lucia'));
      expect(screen.getByText(codeOf('lucia'))).toBeTruthy();

      LIBRARY.fails = false;
      await press('Try again');

      await screen.findByRole('img');
      expect(screen.queryByRole('alert')).toBeNull();
    });

    it('offers to log in again when the session ended', async () => {
      await openList(lucia);
      toggle('Lucía Ferrer', 'Show code');
      await refuse(credentialOf('lucia'), 401);
      expect((await screen.findByRole('alert')).textContent).toContain('Your session ended');

      await press('Log in');

      expect(logIn).toHaveBeenCalled();
    });
  });
});
