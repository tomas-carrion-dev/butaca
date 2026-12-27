import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { composeProject } from './environment';

const run = promisify(execFile);
const UUID = /^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/;

/** A hold lasts 10 minutes. This changes only one, so the other tests keep theirs. */
export async function endHoldIn(seconds: number, holdId: string): Promise<void> {
  if (!UUID.test(holdId)) {
    throw new Error(`"${holdId}" is not the id of a hold`);
  }
  const sql = `UPDATE booking.seat_hold SET expires_at = now() + interval '${seconds} seconds'
    WHERE id = '${holdId}' AND status = 'ACTIVE' RETURNING id`;
  // As the application, like verify.sh
  const command =
    'PGPASSWORD=$(cat /run/butaca/core-password) psql -qAt -h postgres -U butaca_core -d butaca -c "$1"';
  const compose = ['compose', '--project-name', composeProject, 'exec', '-T', 'postgres'];
  const { stdout } = await run('docker', [...compose, 'sh', '-c', command, 'sh', sql], {
    timeout: 15_000,
  });
  if (stdout.trim() !== holdId) {
    throw new Error(`The hold ${holdId} is not active`);
  }
}
