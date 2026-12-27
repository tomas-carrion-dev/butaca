import { Browser, BrowserContext, expect, Page, test as base } from '@playwright/test';
import type { Account } from './api';
import { demoPassword, site } from './environment';

type Cookies = Awaited<ReturnType<BrowserContext['cookies']>>;

interface Visitor {
  /** Already logged in. Without it, nobody is. */
  readonly account?: Account;
  readonly width?: number;
  readonly height?: number;
}

interface Fixtures {
  /** Opens a browser of its own, which shares nothing with the others of the test. */
  readonly open: (visitor?: Visitor) => Promise<Page>;
}

interface WorkerFixtures {
  readonly session: (account: Account) => Promise<Cookies>;
}

/** On the page of Keycloak. */
export async function logIn(page: Page, account: Account): Promise<void> {
  await page.getByLabel('Username or email').fill(account);
  await page.getByLabel('Password', { exact: true }).fill(demoPassword);
  await page.getByRole('button', { name: 'Sign In' }).click();
}

async function newSession(browser: Browser, account: Account): Promise<Cookies> {
  const context = await browser.newContext({ baseURL: site });
  const page = await context.newPage();
  await page.goto('/');
  await page.getByRole('button', { name: 'Log in' }).click();
  await logIn(page, account);
  await expect(page.getByRole('button', { name: 'Log out' })).toBeVisible();
  const cookies = await context.cookies();
  await context.close();
  return cookies;
}

export const test = base.extend<Fixtures, WorkerFixtures>({
  // Only in memory: whoever has these cookies is logged in
  session: [
    async ({ browser }, use) => {
      const sessions = new Map<Account, Promise<Cookies>>();
      await use((account) => {
        const session = sessions.get(account) ?? newSession(browser, account);
        sessions.set(account, session);
        return session;
      });
    },
    { scope: 'worker' },
  ],

  open: async ({ browser, session }, use) => {
    const contexts: BrowserContext[] = [];
    const said: string[] = [];
    await use(async ({ account, width = 1280, height = 800 } = {}) => {
      const context = await browser.newContext({ viewport: { width, height } });
      contexts.push(context);
      if (account) {
        await context.addCookies(await session(account));
      }
      listen(context, said);
      return context.newPage();
    });
    await Promise.all(contexts.map((context) => context.close()));
    expect(said, 'The console of the browser').toEqual([]);
  },
});

/** Errors, and anything in the console: it is the only place where the content policy complains. */
function listen(context: BrowserContext, said: string[]): void {
  context.on('weberror', (error) => said.push(String(error.error())));
  context.on('console', (message) => {
    // The browser writes this for each answer with an error, and some tests want one
    const expected = message.text().startsWith('Failed to load resource');
    // The pages of Keycloak are not ours
    if (!expected && !message.location().url.startsWith(`${site}/auth/`)) {
      said.push(`${message.type()}: ${message.text()}`);
    }
  });
}

export { expect };
