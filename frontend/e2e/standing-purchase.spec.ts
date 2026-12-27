import { newShow } from './support/api';
import { expect, logIn, test } from './support/test';
import { openCode, ticketsOf } from './support/tickets';

test('a visitor buys two standing places and gets a ticket for each person', async ({ open }) => {
  const show = await newShow({
    generalAdmissionSections: [{ name: 'Floor', capacity: 50, priceMinorUnits: 4250 }],
  });
  const page = await open({ width: 1280 });

  await test.step('finds the show and chooses without an account', async () => {
    await page.goto('/');
    await page.getByLabel('Search shows').fill(show.title);
    await page.getByRole('link', { name: show.title }).click();
    await expect(page.getByText('50 of 50 left')).toBeVisible();
    await page.getByRole('link', { name: 'Get tickets for Floor' }).click();
  });

  await test.step('logs in and returns to the same section', async () => {
    await logIn(page, 'buyer');
    await expect(page.getByRole('heading', { name: 'How many places in Floor?' })).toBeVisible();
    await expect(page).toHaveURL(`/shows/${show.showId}/sections/${show.sections[0].sectionId}`);
  });

  await test.step('holds two places, names each person and pays', async () => {
    await page.getByRole('button', { name: 'One place more' }).click();
    await page.getByRole('button', { name: 'Hold 2 places for €85.00' }).click();
    await page.getByLabel('Name of the person in place 1').fill('Lucía Ferrer');
    await page.getByLabel('Name of the person in place 2').fill('Mateo Rey');
    await page.getByRole('button', { name: 'Pay €85.00' }).click();
    await expect(page.getByRole('heading', { name: 'Your purchase is complete' })).toBeVisible();
  });

  await test.step('sees two tickets, each with its name and its code', async () => {
    await page.getByRole('link', { name: 'See your tickets' }).click();
    const tickets = ticketsOf(page, show.title);
    await expect(tickets).toHaveCount(2);
    const codes = new Set<string>();
    for (const name of ['Lucía Ferrer', 'Mateo Rey']) {
      const ticket = tickets.filter({ hasText: name });
      codes.add(await openCode(ticket));
      await expect(
        ticket.getByRole('img', { name: `QR code of ${name}, standing in Floor` }),
      ).toBeVisible();
    }
    expect(codes.size, 'different codes').toBe(2);
  });

  await test.step('the show has two places less', async () => {
    await page.goto(`/shows/${show.showId}`);
    await expect(page.getByText('48 of 50 left')).toBeVisible();
  });
});
