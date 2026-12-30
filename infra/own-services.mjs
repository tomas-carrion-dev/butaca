// Prints the services of this repo, one on each line: the ones of compose.yaml with `build`. CI, the releases
// and verify.sh read them from here. The image of each one is butaca-<service>.
//
// Fails if compose.published.yaml does not have the same ones. Without its line there, a service would be
// built from the sources in silence, instead of downloading the published version.
//
// Usage: node infra/own-services.mjs. Needs Docker with Compose.
import { execFileSync } from 'node:child_process';

const VERSION = 'any';

function servicesOf(...files) {
  const options = files.flatMap((file) => ['--file', file]);
  const configuration = execFileSync('docker', ['compose', ...options, 'config', '--format', 'json'], {
    cwd: import.meta.dirname,
    env: { ...process.env, BUTACA_VERSION: VERSION },
    encoding: 'utf8',
  });
  return Object.entries(JSON.parse(configuration).services);
}

const own = servicesOf('compose.yaml')
  .filter(([, service]) => service.build)
  .map(([name]) => name);
const published = servicesOf('compose.yaml', 'compose.published.yaml')
  .filter(
    ([name, service]) =>
      !service.build &&
      service.pull_policy === 'missing' &&
      service.image === `ghcr.io/tomas-carrion-dev/butaca-${name}:${VERSION}`,
  )
  .map(([name]) => name);

if (own.length === 0 || own.join() !== published.join()) {
  console.error(`compose.yaml builds: ${own.join(', ')}`);
  console.error(`compose.published.yaml downloads: ${published.join(', ')}`);
  console.error('Both must have the same services, each with its image');
  process.exit(1);
}
console.log(own.join('\n'));
