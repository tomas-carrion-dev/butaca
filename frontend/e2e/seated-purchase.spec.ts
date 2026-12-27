import type { Page } from '@playwright/test';
import { newShow } from './support/api';
import { expect, test } from './support/test';
import { ticketsOf } from './support/tickets';

const SEATS = 40;
const ROWS = ['A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'J', 'K', 'L', 'M'];

test('a buyer chooses seats with the keyboard on a phone and each name gets its seat', async ({
  open,
}) => {
  const show = await newShow({
    numberedSections: [
      {
        name: 'Circle',
        priceMinorUnits: 6400,
        rows: ROWS.map((label) => ({ label, seatCount: SEATS })),
      },
    ],
  });
  const page = await open({ account: 'buyer', width: 360, height: 640 });
  await page.goto(`/shows/${show.showId}/sections/${show.sections[0].sectionId}`);

  await test.step('every seat of the first row is in view when it has the focus', async () => {
    await expect(page.getByRole('grid', { name: 'Seats in Circle' })).toBeVisible();
    await page.getByRole('radio', { name: 'Map' }).focus();
    await page.keyboard.press('Tab');
    await expectFocusInView(page, 'Row A, seat 1');
    for (let seat = 2; seat <= SEATS; seat++) {
      await page.keyboard.press('ArrowRight');
      await expectFocusInView(page, `Row A, seat ${seat}`);
    }
    await page.keyboard.press('Home');
    await expectFocusInView(page, 'Row A, seat 1');
  });

  await test.step('chooses the last seat of that row and one of the last row', async () => {
    await page.keyboard.press('End');
    await page.keyboard.press('Space');
    // The bar with the chosen seats is taller now
    for (const row of ROWS.slice(1)) {
      await page.keyboard.press('ArrowDown');
      await expectFocusInView(page, `Row ${row}, seat ${SEATS}`);
    }
    await page.keyboard.press('ArrowLeft');
    await expectFocusInView(page, 'Row M, seat 39');
    await page.keyboard.press('Space');
  });

  await test.step('holds them and pays with a name in each seat', async () => {
    await page.getByRole('button', { name: 'Hold 2 seats for €128.00' }).click();
    await page.getByLabel('Name of the person in row A, seat 40').fill('Lucía Ferrer');
    await page.getByLabel('Name of the person in row M, seat 39').fill('Mateo Rey');
    await page.getByRole('button', { name: 'Pay €128.00' }).click();
    await expect(page.getByRole('heading', { name: 'Your purchase is complete' })).toBeVisible();
  });

  await test.step('each ticket has the name that was written for its seat', async () => {
    await page.goto('/tickets');
    const tickets = ticketsOf(page, show.title);
    await expect(tickets).toHaveCount(2);
    for (const [name, row, seat] of [
      ['Lucía Ferrer', 'A', '40'],
      ['Mateo Rey', 'M', '39'],
    ]) {
      const ticket = tickets.filter({ hasText: name });
      await expect(ticket.getByRole('definition')).toHaveText([row, seat]);
    }
  });
});

/**
 * The seat with the focus is this one, and all of it is visible. `toBeInViewport` does not see that
 * something covers it, so this compares it with what can: the letter of its row, which stays while
 * the map scrolls, and the bar with the chosen seats.
 */
async function expectFocusInView(page: Page, name: string): Promise<void> {
  await expect
    .poll(() => page.evaluate(focusedSeat), { message: name, timeout: 2_000 })
    .toEqual({ name, hiddenBy: [] });
}

/** Runs in the browser. */
function focusedSeat() {
  const seat = document.activeElement;
  const box = (element?: Element | null) => element?.getBoundingClientRect() ?? new DOMRect();
  const { left, right, top, bottom } = box(seat);
  const map = box(seat?.closest('[role=grid]'));
  const letter = box(seat?.closest('[role=row]')?.querySelector('[role=rowheader]'));
  const bar = box(document.querySelector('[aria-label="Chosen seats"]'));
  // Fractions of a pixel are rounding
  const beyond = {
    'the letter of its row': letter.right - left > 1,
    'the side of the map': map.left - left > 1 || right - map.right > 1,
    'the side of the screen': left < -1 || right - innerWidth > 1,
    'the top of the screen': top < -1,
    'the bar with the chosen seats': bottom - bar.top > 1,
    'the bottom of the screen': bottom - innerHeight > 1,
  };
  return {
    name: seat?.getAttribute('aria-label'),
    hiddenBy: Object.entries(beyond).flatMap(([what, hides]) => (hides ? [what] : [])),
  };
}
