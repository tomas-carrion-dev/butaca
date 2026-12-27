import type { Locator, Page } from '@playwright/test';

/** The tickets of a show in "My tickets", which also has the ones that other tests bought. */
export function ticketsOf(page: Page, showTitle: string): Locator {
  return page
    .locator('section')
    .filter({ has: page.getByRole('heading', { name: showTitle }) })
    .getByRole('listitem');
}

/** Opens the code of a ticket and returns it as text. */
export async function openCode(ticket: Locator): Promise<string> {
  await ticket.getByRole('button', { name: 'Show code' }).click();
  await ticket.getByText('Code as text').click();
  return ticket.getByRole('group').getByRole('paragraph').innerText();
}
