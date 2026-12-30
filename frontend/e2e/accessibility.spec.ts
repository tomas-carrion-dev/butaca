import type { ShowDetails } from '../src/app/core/api/butaca-v1';
import { expectAccessible } from './support/accessibility';
import { newShow, placeHold, startOrder } from './support/api';
import { endHoldIn } from './support/database';
import { expect, test } from './support/test';
import { openCode, ticketsOf } from './support/tickets';

// Every page of app.routes.ts that shows something, and its states. `signed-in` shows nothing.
// Each call of expectAccessible is one of them, on a phone and on a computer.

const bothSections = () =>
  newShow({
    numberedSections: [
      {
        name: 'Circle',
        priceMinorUnits: 6400,
        rows: ['A', 'B', 'C'].map((label) => ({ label, seatCount: 20 })),
      },
    ],
    generalAdmissionSections: [{ name: 'Floor', capacity: 50, priceMinorUnits: 4250 }],
  });

const sectionNamed = ({ sections }: ShowDetails, wanted: string) =>
  sections.find(({ name }) => name === wanted)?.sectionId ?? '';

const holdFloor = (show: ShowDetails) =>
  placeHold({ showId: show.showId, sectionId: sectionNamed(show, 'Floor'), quantity: 1 });

async function buyFloor(show: ShowDetails, paymentToken: string): Promise<string> {
  const { holdId } = await holdFloor(show);
  const attendees = [{ name: 'Lucía Ferrer' }];
  return (await startOrder({ holdId, paymentToken, attendees })).orderId;
}

test('accessibility of the pages for everyone', async ({ open }) => {
  const show = await bothSections();
  const page = await open();

  await page.goto('/');
  await expect(page.getByRole('listitem').first()).toBeVisible();
  await expectAccessible(page, 'list of shows');
  await page.getByLabel('Search shows').fill(`No ${show.title}`);
  await expect(page.getByRole('heading', { name: /^No shows match/ })).toBeVisible();
  await expectAccessible(page, 'list of shows, nothing found');

  await page.goto(`/shows/${show.showId}`);
  await expect(page.getByText('50 of 50 left')).toBeVisible();
  await expectAccessible(page, 'show');

  await page.goto('/login-failed');
  await expect(page.getByRole('heading', { name: 'We could not log you in' })).toBeVisible();
  await expectAccessible(page, 'login failed');
});

test('accessibility of choosing places', async ({ open }) => {
  const show = await bothSections();
  const page = await open({ account: 'buyer' });

  await page.goto(`/shows/${show.showId}/sections/${sectionNamed(show, 'Floor')}`);
  await expect(page.getByRole('button', { name: 'Hold 1 place for €42.50' })).toBeVisible();
  await expectAccessible(page, 'choose places, how many');

  await page.goto(`/shows/${show.showId}/sections/${sectionNamed(show, 'Circle')}`);
  await page.getByRole('gridcell', { name: 'Row A, seat 1', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Hold 1 seat for €64.00' })).toBeVisible();
  await expectAccessible(page, 'choose places, map');
  await page.getByRole('radio', { name: 'List' }).check();
  await expect(page.getByRole('checkbox', { name: 'Seat 1', exact: true })).toBeChecked();
  await expectAccessible(page, 'choose places, list');
});

test('accessibility of paying', async ({ open }) => {
  const show = await bothSections();
  const { holdId } = await holdFloor(show);
  const page = await open({ account: 'buyer' });

  await page.goto(`/holds/${holdId}`);
  await expect(page.getByLabel('Name of the person in place 1')).toBeVisible();
  await expectAccessible(page, 'hold, payment');
  await page.getByRole('button', { name: 'Give up this place' }).click();
  await expect(page.getByRole('dialog')).toBeVisible();
  await expectAccessible(page, 'hold, dialog to give it up');

  await endHoldIn(0, holdId);
  await page.reload();
  await expect(page.getByRole('heading', { name: 'The time to pay ran out' })).toBeVisible();
  await expectAccessible(page, 'hold, expired');
});

test('accessibility of the purchases, the tickets and the door', async ({ open }) => {
  const show = await bothSections();
  const [completed, cancelled] = [
    await buyFloor(show, 'tok_ok'),
    await buyFloor(show, 'tok_authorize_decline'),
  ];
  const page = await open({ account: 'buyer' });

  await page.goto(`/orders/${completed}`);
  await expect(page.getByRole('heading', { name: 'Your purchase is complete' })).toBeVisible();
  await expectAccessible(page, 'purchase, complete');
  await page.goto(`/orders/${cancelled}`);
  await expect(page.getByRole('heading', { name: 'This purchase was cancelled' })).toBeVisible();
  await expectAccessible(page, 'purchase, cancelled');

  await page.goto('/orders');
  await expect(page.getByRole('link', { name: show.title })).toHaveCount(2);
  await expectAccessible(page, 'list of purchases');

  await page.goto('/tickets');
  const code = await openCode(ticketsOf(page, show.title));
  await expect(page.getByRole('img', { name: /^QR code of/ })).toBeVisible();
  await expectAccessible(page, 'list of tickets, with a code open');

  await page.goto('/check-in');
  await expect(page.getByRole('heading', { name: 'You cannot open this page' })).toBeVisible();
  await expectAccessible(page, 'no permission');

  const gate = await open({ account: 'gate-staff' });
  await gate.goto('/check-in');
  await expect(gate.getByRole('listitem').first()).toBeVisible();
  await expectAccessible(gate, 'check-in, choose a show');

  await gate.goto(`/check-in/${show.showId}`);
  await gate.getByLabel('Ticket code').fill(code);
  await gate.getByRole('button', { name: 'Check' }).click();
  await expect(gate.getByRole('heading', { name: 'Let them in' })).toBeVisible();
  await expectAccessible(gate, 'check-in, accepted');
  await gate.getByLabel('Ticket code').fill('not a ticket');
  await gate.getByRole('button', { name: 'Check' }).click();
  await expect(gate.getByRole('heading', { name: 'Not valid' })).toBeVisible();
  await expectAccessible(gate, 'check-in, rejected');
});
