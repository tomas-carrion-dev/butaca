import { expect, test } from './support/test';

test('fails on purpose, to see what CI uploads', async ({ open }) => {
  const page = await open();
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Shows' })).toHaveText('Something else');
});
