import { defineConfig, globalIgnores } from 'eslint/config';
import js from '@eslint/js';
import angular from 'angular-eslint';
import boundaries from 'eslint-plugin-boundaries';
import tseslint from 'typescript-eslint';

const element = (type) => ({ element: { type } });

const sizeLimits = {
  complexity: ['error', 10],
  'max-depth': ['error', 3],
  'max-lines-per-function': ['error', { max: 30, skipBlankLines: true, skipComments: true }],
  'max-params': ['error', 4],
};

export default defineConfig(
  // butaca-v1.ts is generated. api:check compares it with the contract
  globalIgnores([
    'dist',
    '.angular',
    'coverage',
    'playwright-report',
    'test-results',
    'src/app/core/api/butaca-v1.ts',
  ]),
  {
    files: ['src/**/*.ts'],
    extends: [
      js.configs.recommended,
      tseslint.configs.recommendedTypeChecked,
      angular.configs.tsRecommended,
    ],
    processor: angular.processInlineTemplates,
    languageOptions: {
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
    },
    plugins: { boundaries },
    settings: {
      'import/resolver': { typescript: { project: 'tsconfig.app.json' } },
      'boundaries/elements': [
        { type: 'core', pattern: 'src/app/core' },
        { type: 'shared', pattern: 'src/app/shared' },
        { type: 'feature', pattern: 'src/app/features/*', capture: ['name'] },
      ],
    },
    rules: {
      // Anything not allowed here fails, including one feature importing from another
      'boundaries/dependencies': [
        'error',
        {
          default: 'disallow',
          policies: [
            { from: element('core'), allow: { to: element('shared') } },
            { from: element('feature'), allow: { to: element('core') } },
            { from: element('feature'), allow: { to: element('shared') } },
          ],
        },
      ],
      '@angular-eslint/component-selector': [
        'error',
        { type: 'element', prefix: 'butaca', style: 'kebab-case' },
      ],
      '@angular-eslint/directive-selector': [
        'error',
        { type: 'attribute', prefix: 'butaca', style: 'camelCase' },
      ],
      ...sizeLimits,
    },
  },
  {
    // With types, because a forgotten await is what most often makes a test fail only sometimes
    files: ['e2e/**/*.ts'],
    extends: [js.configs.recommended, tseslint.configs.recommendedTypeChecked],
    languageOptions: {
      parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname },
    },
    rules: sizeLimits,
  },
  {
    files: ['src/**/*.spec.ts', 'e2e/**/*.spec.ts'],
    rules: { 'max-lines-per-function': 'off' },
  },
  {
    files: ['src/**/*.html'],
    extends: [angular.configs.templateRecommended, angular.configs.templateAccessibility],
  },
);
