import { render, screen } from '@testing-library/angular';
import { Message } from './message';

describe('Message', () => {
  it.each([
    ['info', 'status', 'Note:'],
    ['success', 'status', 'Done:'],
    ['error', 'alert', 'Error:'],
  ] as const)('announces %s as %s and says its kind in words', async (kind, role, name) => {
    await render(`<butaca-message kind="${kind}">The seats are on sale.</butaca-message>`, {
      imports: [Message],
    });

    const text = screen.getByRole(role).textContent.replace(/\s+/g, ' ').trim();
    expect(text).toBe(`${name} The seats are on sale.`);
  });

  it('gives each kind a different icon', async () => {
    await render(
      `<butaca-message kind="info" /><butaca-message kind="success" /><butaca-message kind="error" />`,
      { imports: [Message] },
    );

    const icons = [...document.querySelectorAll('path')].map((path) => path.getAttribute('d'));
    expect(new Set(icons).size).toBe(3);
  });
});
