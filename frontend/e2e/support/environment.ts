/**
 * Which environment the tests use. Without a default value, because it could be the one where
 * someone keeps their data: the tests create shows and change the database.
 */
function given(name: string): string {
  const value = process.env[name];
  if (!value) {
    throw new Error(`${name} is missing. Start the tests with: bash frontend/e2e/run.sh`);
  }
  return value;
}

export const site = given('BUTACA_E2E_SITE');
export const composeProject = given('BUTACA_E2E_PROJECT');
/** All the demo accounts share it. */
export const demoPassword = given('BUTACA_E2E_PASSWORD');
