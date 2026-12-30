import { newShow, placesLeft } from './support/api';
import { expect, test } from './support/test';
import { ticketsOf } from './support/tickets';

test('a declined card charges nothing and the places go back on sale', async ({ open }) => {
  const show = await newShow({
    generalAdmissionSections: [{ name: 'Floor', capacity: 50, priceMinorUnits: 4250 }],
  });
  const [floor] = show.sections;
  const page = await open({ account: 'buyer' });

  await page.goto(`/shows/${show.showId}/sections/${floor.sectionId}`);
  await page.getByRole('button', { name: 'Hold 1 place for €42.50' }).click();
  await page.getByLabel('Name of the person in place 1').fill('Lucía Ferrer');
  expect(await placesLeft(show, floor)).toBe(49);
  await page.getByRole('radio', { name: 'Declined by the bank' }).check();
  await page.getByRole('button', { name: 'Pay €42.50' }).click();

  await expect(page.getByRole('heading', { name: 'This purchase was cancelled' })).toBeVisible();
  await expect(page.getByText('The bank declined the card.')).toBeVisible();
  await expect(page.getByText('Not charged', { exact: true })).toBeVisible();

  await page.getByRole('link', { name: 'Back to the show' }).click();
  await expect(page.getByText('50 of 50 left')).toBeVisible();

  await page.getByRole('link', { name: 'My tickets' }).click();
  // The list arrived
  await expect(page.getByRole('status')).toHaveText(/^(First )?\d+ tickets?$|do not have tickets/);
  await expect(ticketsOf(page, show.title)).toHaveCount(0);
});
