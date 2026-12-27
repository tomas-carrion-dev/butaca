import { newShow, placesLeft } from './support/api';
import { endHoldIn } from './support/database';
import { expect, test } from './support/test';

test('a hold that is not paid in time ends by itself and its places return', async ({ open }) => {
  const show = await newShow({
    generalAdmissionSections: [{ name: 'Floor', capacity: 50, priceMinorUnits: 4250 }],
  });
  const [floor] = show.sections;
  const page = await open({ account: 'buyer' });

  await page.goto(`/shows/${show.showId}/sections/${floor.sectionId}`);
  await page.getByRole('button', { name: 'Hold 1 place for €42.50' }).click();
  await expect(page.getByRole('timer').first()).toHaveText(/^(10:00|09:\d\d)$/);
  expect(await placesLeft(show, floor)).toBe(49);

  await endHoldIn(15, new URL(page.url()).pathname.split('/')[2]);
  await page.reload();
  await expect(page.getByRole('timer').first()).toHaveText(/^00:(1[0-5]|0[1-9])$/);
  await expect(page.getByRole('heading', { name: 'The time to pay ran out' })).toBeVisible({
    timeout: 20_000,
  });

  // The page says it at once. The job that returns the places runs every 5 seconds
  await expect.poll(() => placesLeft(show, floor), { timeout: 15_000 }).toBe(50);
});
