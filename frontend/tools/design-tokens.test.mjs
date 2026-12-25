import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { test } from 'node:test';

const SHARED = 'src/app/shared';
const withoutComments = (css) => css.replace(/\/\*[\s\S]*?\*\//g, '');
const tokens = new Map(
  [
    ...withoutComments(readFileSync('src/styles/tokens.css', 'utf8')).matchAll(
      /(--[\w-]+):\s*([^;]+);/g,
    ),
  ].map(([, name, value]) => [name, value]),
);

// --- Contrast, as WCAG 2.2 defines it ---

function luminance(token) {
  const hex = tokens.get(token)?.match(/^#([\da-f]{6})$/i)?.[1];
  assert.ok(hex, `${token} must be a colour like #16201b`);
  const [red, green, blue] = hex.match(/../g).map((pair) => {
    const channel = parseInt(pair, 16) / 255;
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
}

function contrast(one, other) {
  const [dark, light] = [luminance(one), luminance(other)].sort((a, b) => a - b);
  return (light + 0.05) / (dark + 0.05);
}

const TEXT = 4.5;
const CONTROL = 3;
const everywhere = ['--color-page', '--color-paper', '--color-mine'];

// Every pair that docs/product/design.md allows. A new pair is added here first
const allowed = [
  ['--color-text', everywhere, TEXT],
  ['--color-text-soft', everywhere, TEXT],
  ['--color-danger', everywhere, TEXT],
  ['--color-success', ['--color-page', '--color-paper'], TEXT],
  ['--color-on-action', ['--color-action'], TEXT],
  ['--color-mine', ['--color-text'], TEXT],
  ['--color-border', everywhere, CONTROL],
  ['--color-focus', everywhere, CONTROL],
];

for (const [front, backgrounds, minimum] of allowed) {
  for (const background of backgrounds) {
    test(`${front} on ${background} has a contrast of ${minimum}:1`, () => {
      const ratio = contrast(front, background);
      assert.ok(ratio >= minimum, `it has ${ratio.toFixed(2)}:1`);
    });
  }
}

// --- No raw values in the shared components ---

const RAW_COLOR = /#[\da-f]{3,8}\b|\b(?:rgb|hsl|hwb|lab|lch|oklab|oklch|color|color-mix)a?\(/i;
const RAW_SIZE =
  /(?<![\w-])-?(?:\d+\.)?\d*\.?\d+(?:px|r?em|r?lh|ch|ex|[sld]?v[wh]|vmin|vmax|m?s|pt)\b/i;
const COLOR_PROPERTY =
  /-color$|^(?:color|fill|stroke|background|border|outline|box-shadow|text-shadow)/;
const COLOR_KEYWORDS = new Set([
  'transparent',
  'currentcolor',
  'none',
  'inherit',
  'solid',
  'dashed',
]);
const NUMERIC_PROPERTY = /^(?:font-weight|line-height|z-index|border-radius)$/;

function namesAColor(property, value) {
  if (!COLOR_PROPERTY.test(property) || /-(?:style|radius|offset|color-scheme)$/.test(property)) {
    return false;
  }
  const words = value.replace(/--[\w-]+|[\w-]+\(|\bfrom\b|\bat\b/g, ' ').match(/[a-z]+/gi) ?? [];
  const positions = new Set(['deg', 'top', 'bottom', 'left', 'right']);
  return words.some((word) => !COLOR_KEYWORDS.has(word.toLowerCase()) && !positions.has(word));
}

function rawValues(css) {
  // The condition of a media query cannot use a token, so only the declarations count
  const declarations = withoutComments(css).matchAll(/(?<=[{;]\s*)([\w-]+):\s*([^;{}]+)(?=[;}])/g);
  return [...declarations]
    .filter(([, property, value]) => {
      const unknownToken = [...value.matchAll(/var\((--[\w-]+)/g)].some(([, t]) => !tokens.has(t));
      return (
        unknownToken ||
        RAW_COLOR.test(value) ||
        RAW_SIZE.test(value) ||
        namesAColor(property, value) ||
        (NUMERIC_PROPERTY.test(property) && /^[\d.]+$/.test(value.trim()))
      );
    })
    .map(([, property, value]) => `${property}: ${value.trim()}`);
}

const files = readdirSync(SHARED, { recursive: true }).map((file) => join(SHARED, file));

for (const file of files.filter((name) => name.endsWith('.css'))) {
  test(`${file} uses only tokens`, () => {
    assert.deepEqual(rawValues(readFileSync(file, 'utf8')), []);
  });
}

test('the shared components keep their styles in the .css files, where they are checked', () => {
  const inline = files
    .filter((name) => name.endsWith('.ts') && !name.endsWith('.spec.ts'))
    .filter((name) => /\bstyles\s*:|\[?\bstyle(?:\.[\w-]+)?\]?=/.test(readFileSync(name, 'utf8')));
  assert.deepEqual(inline, []);
});

for (const declaration of [
  'color: #8c0d19',
  'color: red',
  'border: var(--line) solid tomato',
  'background: rgb(0 0 0 / 50%)',
  'color: var(--color-text, red)',
  'accent-color: tomato',
  'padding: 13px',
  'margin: 0 auto .5rem',
  'transition: color 200ms',
  'line-height: 1.2',
  'color: var(--color-dangre)',
]) {
  test(`detects ${declaration}`, () => {
    assert.deepEqual(rawValues(`p {\n  ${declaration};\n}`), [declaration]);
  });
}
