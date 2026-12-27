import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { composeProject } from './environment';

const run = promisify(execFile);
const UUID = /^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/;

// As the application, like verify.sh. psql puts the values only in what it reads from its input
const END_HOLD = `PGPASSWORD=$(cat /run/butaca/core-password) psql -qAt -h postgres \\
  -U butaca_core -d butaca -v ON_ERROR_STOP=1 -v hold="$1" -v seconds="$2" <<'SQL'
UPDATE booking.seat_hold SET expires_at = now() + make_interval(secs => :'seconds'::int)
WHERE id = :'hold'::uuid AND status = 'ACTIVE' RETURNING id;
SQL
`;

/** A hold lasts 10 minutes. This changes only one, so the other tests keep theirs. */
export async function endHoldIn(seconds: number, holdId: string): Promise<void> {
  if (!UUID.test(holdId)) {
    throw new Error(`"${holdId}" is not the id of a hold`);
  }
  const postgres = ['compose', '--project-name', composeProject, 'exec', '-T', 'postgres'];
  const command = [...postgres, 'sh', '-c', END_HOLD, 'sh', holdId, String(seconds)];
  const { stdout } = await run('docker', command, { timeout: 15_000 });
  if (stdout.trim() !== holdId) {
    throw new Error(`The hold ${holdId} is not active`);
  }
}
