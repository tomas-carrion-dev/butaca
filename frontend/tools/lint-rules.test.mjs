import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ESLint } from 'eslint';
import tseslint from 'typescript-eslint';

// The files do not exist on disk, so rules that need type information are off
const eslint = new ESLint({
  overrideConfig: [
    {
      files: ['**/*.ts'],
      ...tseslint.configs.disableTypeChecked,
      languageOptions: { parserOptions: { projectService: false } },
    },
  ],
});

async function violations(filePath, code) {
  const results = await eslint.lintText(code, { filePath });
  return results.flatMap((result) => result.messages.map((message) => message.ruleId));
}

const importing = (path) =>
  `import { ShowListPage } from '${path}';\nexport const x = ShowListPage;\n`;
const component = (template) =>
  `import { Component } from '@angular/core';
@Component({ selector: 'butaca-x', template: \`${template}\` })
export class X {}
`;

const rejected = [
  [
    'a feature importing from another feature',
    'src/app/features/checkout/x.ts',
    importing('../shows/show-list-page'),
    'boundaries/dependencies',
  ],
  [
    'a feature loading another feature lazily',
    'src/app/features/checkout/x.ts',
    `export const x = () => import('../shows/show-list-page');\n`,
    'boundaries/dependencies',
  ],
  [
    'core importing from a feature',
    'src/app/core/x.ts',
    importing('../features/shows/show-list-page'),
    'boundaries/dependencies',
  ],
  [
    'shared importing from a feature',
    'src/app/shared/x.ts',
    importing('../features/shows/show-list-page'),
    'boundaries/dependencies',
  ],
  [
    'shared importing from core',
    'src/app/shared/x.ts',
    `import type { Money } from '../core/api/butaca-v1';\nexport type X = Money;\n`,
    'boundaries/dependencies',
  ],
  [
    'an image without alternative text',
    'src/app/shared/x.ts',
    component('<img src="a.png">'),
    '@angular-eslint/template/alt-text',
  ],
  [
    'more than four parameters',
    'src/app/shared/x.ts',
    'export const x = (a: 1, b: 1, c: 1, d: 1, e: 1) => [a, b, c, d, e];\n',
    'max-params',
  ],
  ['an empty catch', 'src/app/shared/x.ts', 'try { JSON.parse(""); } catch {}\n', 'no-empty'],
];

for (const [name, filePath, code, rule] of rejected) {
  test(`rejects ${name}`, async () => {
    assert.ok((await violations(filePath, code)).includes(rule));
  });
}

// This rule needs the types, so the text takes the place of a file that exists
test('rejects a forgotten await in an end-to-end test', async () => {
  const typed = new ESLint();
  const spec = (check) => `import { expect, test } from './support/test';
test('x', async ({ open }) => {
  const page = await open();
  ${check} expect(page).toHaveURL('/');
});
`;
  const rules = async (check) => {
    const [{ messages }] = await typed.lintText(spec(check), { filePath: 'e2e/door.spec.ts' });
    return messages.map(({ ruleId }) => ruleId);
  };
  assert.deepEqual(await rules(''), ['@typescript-eslint/no-floating-promises']);
  assert.deepEqual(await rules('await'), []);
});

test('allows imports inside the same feature', async () => {
  assert.deepEqual(
    await violations('src/app/features/shows/x.ts', importing('./show-list-page')),
    [],
  );
});

test('allows a feature to import an API type from core', async () => {
  const code = `import type { Money } from '../../core/api/butaca-v1';\nexport type X = Money;\n`;
  assert.deepEqual(await violations('src/app/features/shows/x.ts', code), []);
});
