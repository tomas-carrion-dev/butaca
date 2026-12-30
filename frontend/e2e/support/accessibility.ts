import AxeBuilder from '@axe-core/playwright';
import { expect, Page, test } from '@playwright/test';

const WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22a', 'wcag22aa'];

/** Checks what the page shows now, on a phone and on a computer. Without exceptions. */
export async function expectAccessible(page: Page, state: string): Promise<void> {
  await test.step(`Accessibility: ${state}`, async () => {
    for (const width of [360, 1280]) {
      await page.setViewportSize({ width, height: 800 });
      // A color that is still changing has another contrast
      await page.waitForFunction(() => document.getAnimations().length === 0);
      const { violations } = await new AxeBuilder({ page }).withTags(WCAG).analyze();
      const found = violations.map(
        ({ id, help, nodes }) => `${id}, ${help}: ${nodes.map(({ html }) => html).join(' ')}`,
      );
      expect(found, `${state}, ${width} px`).toEqual([]);
    }
  });
}
