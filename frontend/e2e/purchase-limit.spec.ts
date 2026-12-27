import type { PurchaseLimitExceededProblem } from '../src/app/core/api/butaca-v1';
import { newShow } from './support/api';
import { expect, test } from './support/test';

test('the server refuses more tickets than the limit, also from a page that is out of date', async ({
  open,
}) => {
  const show = await newShow({
    limit: 2,
    generalAdmissionSections: [{ name: 'Floor', capacity: 50, priceMinorUnits: 4250 }],
  });
  const section = `/shows/${show.showId}/sections/${show.sections[0].sectionId}`;
  const reached = 'You have reached the limit of 2 tickets for this show.';
  const buying = await open({ account: 'buyer' });
  const outdated = await buying.context().newPage();
  // Before the purchase, it already knows that the buyer can have 2
  const allowance = outdated.waitForResponse('**/allowance');
  await outdated.goto(section);
  await (await allowance).finished();

  await buying.goto(section);
  await buying.getByRole('button', { name: 'One place more' }).click();
  await buying.getByRole('button', { name: 'Hold 2 places for €85.00' }).click();
  await buying.getByLabel('Name of the person in place 1').fill('Lucía Ferrer');
  await buying.getByLabel('Name of the person in place 2').fill('Mateo Rey');
  await buying.getByRole('button', { name: 'Pay €85.00' }).click();
  await expect(buying.getByRole('heading', { name: 'Your purchase is complete' })).toBeVisible();

  const refusal = outdated.waitForResponse('**/api/v1/holds');
  await outdated.getByRole('button', { name: 'Hold 1 place for €42.50' }).click();
  const { type } = (await (await refusal).json()) as PurchaseLimitExceededProblem;
  expect(type).toBe('/problems/purchase-limit-exceeded');
  await expect(outdated.getByText(reached)).toBeVisible();

  await outdated.goto(section);
  await expect(outdated.getByText(reached)).toBeVisible();
  await expect(outdated.getByRole('button', { name: /^Hold/ })).toHaveCount(0);
});
