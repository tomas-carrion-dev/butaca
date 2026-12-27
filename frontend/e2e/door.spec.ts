import type { Page } from '@playwright/test';
import { newShow, placeHold, startOrder } from './support/api';
import { expect, test } from './support/test';
import { openCode, ticketsOf } from './support/tickets';

test('the gate staff let each ticket in once', async ({ open }) => {
  const show = await newShow({
    generalAdmissionSections: [{ name: 'Floor', capacity: 50, priceMinorUnits: 4250 }],
  });
  const { holdId } = await placeHold({
    showId: show.showId,
    sectionId: show.sections[0].sectionId,
    quantity: 1,
  });
  const attendees = [{ name: 'Lucía Ferrer' }];
  const { orderId } = await startOrder({ holdId, paymentToken: 'tok_ok', attendees });

  const buyer = await open({ account: 'buyer', width: 360 });
  await buyer.goto(`/orders/${orderId}`);
  await buyer.getByRole('link', { name: 'See your tickets' }).click();
  const ticket = ticketsOf(buyer, show.title);
  const code = await openCode(ticket);

  const gate = await open({ account: 'gate-staff', width: 360 });
  await gate.goto('/check-in');
  await gate.getByLabel('Search shows').fill(show.title);
  await gate.getByRole('link', { name: show.title }).click();
  await read(gate, code);
  await expect(lastResult(gate)).toHaveText('Let them in');
  await expect(gate.getByText('Lucía Ferrer')).toBeVisible();
  await read(gate, code);
  await expect(lastResult(gate)).toHaveText('Already scanned here');

  const otherGate = await open({ account: 'gate-staff', width: 360 });
  await otherGate.goto(`/check-in/${show.showId}`);
  await read(otherGate, code);
  await expect(lastResult(otherGate)).toHaveText('Already used');
  await read(otherGate, withOneCharacterChanged(code));
  await expect(lastResult(otherGate)).toHaveText('Not valid');

  await buyer.reload();
  await expect(ticket.getByText('Already used')).toBeVisible();
  await expect(ticket.getByRole('button', { name: 'Show code' })).toHaveCount(0);
});

async function read(page: Page, code: string): Promise<void> {
  await page.getByLabel('Ticket code').fill(code);
  await page.getByRole('button', { name: 'Check' }).click();
}

/** The newest one is the first. */
const lastResult = (page: Page) => page.getByRole('heading', { level: 2 }).first();

/** In the middle, because the last character of a base64 text can have bits that nobody reads. */
function withOneCharacterChanged(code: string): string {
  const middle = Math.floor(code.length / 2);
  return code.slice(0, middle) + (code[middle] === 'A' ? 'B' : 'A') + code.slice(middle + 1);
}
