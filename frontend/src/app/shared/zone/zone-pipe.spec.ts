import { ZonePipe } from './zone-pipe';

describe('ZonePipe', () => {
  afterEach(() => vi.unstubAllEnvs());

  it.each([
    ['America/Argentina/Buenos_Aires', '2027-01-30T21:00:00Z', 'GMT-3'],
    ['Asia/Kolkata', '2027-01-30T21:00:00Z', 'GMT+5:30'],
    ['Europe/Madrid', '2027-01-30T21:00:00Z', 'GMT+1'],
    ['Europe/Madrid', '2027-07-30T21:00:00Z', 'GMT+2'],
  ])('says the zone of %s on %s', (zone, date, expected) => {
    vi.stubEnv('TZ', zone);

    expect(new ZonePipe().transform(date)).toBe(expected);
  });
});
