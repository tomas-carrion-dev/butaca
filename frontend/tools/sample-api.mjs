// Fictional shows to work on the website before the API has any. Run it instead of `core`:
//   node tools/sample-api.mjs
// Special searches: "slow" takes three seconds and "error" fails every other time.
import { createServer } from 'node:http';

const HOST = '127.0.0.1';
const PORT = 8091;
const DEFAULT_LIMIT = 20;
const SLOW_MS = 3000;
const HOUR = 3_600_000;
const DAY = 24 * HOUR;

const id = (group, number) => `00000000-0000-4000-8000-${group}${String(number).padStart(11, '0')}`;
const euros = (amount) => ({ currency: 'EUR', minorUnits: amount * 100 });

// The dates move with today, so each case stays as it is
function inDays(days, hour) {
  const date = new Date(Date.now() + days * DAY);
  date.setHours(Math.floor(hour), (hour % 1) * 60, 0, 0);
  return date.toISOString();
}

function numbered(name, price, { rows, seats, left }) {
  return { kind: 'NUMBERED', name, price, rows, seats, capacity: rows * seats, left };
}

function standing(name, price, { capacity, left }) {
  return { kind: 'GENERAL_ADMISSION', name, price, rows: 0, seats: 0, capacity, left };
}

const theatre = [
  numbered('Stalls', 42, { rows: 14, seats: 22, left: 131 }),
  numbered('Balcony', 24, { rows: 5, seats: 18, left: 58 }),
];
const club = [standing('Floor', 18, { capacity: 260, left: 143 })];
const arena = [
  numbered('Circle', 64, { rows: 8, seats: 40, left: 47 }),
  standing('Floor', 38, { capacity: 900, left: 212 }),
];
const soldOut = (sections) => sections.map((section) => ({ ...section, left: 0 }));

const shows = [
  { title: 'The Last Tram', venue: 'Sala Pontón', days: 0, hour: 0, sections: club },
  { title: 'Eleven Doors', venue: 'Teatro Almirante', days: 4, hour: 20, sections: theatre },
  {
    title: 'Irene Valcárcel Quartet plays jazz standards',
    venue: 'Sala Pontón',
    days: 6,
    hour: 21.5,
    sections: soldOut(club),
  },
  { title: 'Los Faroles: the farewell concert', venue: 'Palacio del Puerto', days: 9, hour: 21 },
  {
    title: 'Salt and Iron',
    venue: 'Teatro Almirante',
    days: 10,
    hour: 19.5,
    sections: [
      { ...theatre[0], left: 0 },
      { ...theatre[1], left: 2 },
    ],
  },
  {
    title:
      'The Complete and Mostly Accurate History of the Lighthouse Keepers of Cape Finisterre, Told by Their Neighbours in Two Acts and One Very Long Interval',
    venue: 'Auditorio Municipal Compositora Remedios Castellanos de la Ribera',
    days: 11,
    hour: 18,
    sections: theatre,
  },
  {
    title: 'Weather for Ships',
    venue: 'Teatro Almirante',
    days: 57,
    hour: 19.5,
    salesOpenIn: 11,
    sections: theatre,
  },
  { title: 'Slow Train to Ourense', venue: 'Sala Pontón', days: 12, hour: 22, slow: true },
  { title: 'A Piano Falls', venue: 'Teatro Almirante', days: 13, hour: 20, fails: 'availability' },
  { title: 'No Signal', venue: 'Sala Pontón', days: 14, hour: 22, fails: 'details' },
  ...[
    'Marta Quiroga, jazz trio',
    'The Understudy',
    'Nine Winters',
    'Orquesta del Norte: Brahms',
    'Two Chairs and a Goat',
    'Low Tide Choir',
    'The Clockmaker Lies',
    'Bruno Salas: stand-up',
    'Paper Boats',
    'Hermanas Ledo, jazz and fado',
    'The Inspector Is Late',
    'Tin Roof Sessions',
    'A House by the Quarry',
    'Coro de Cámara de Lugo',
    'The Second Violin',
    'Rooftop Jazz with Olga Neira',
  ].map((title, index) => ({
    title,
    venue: ['Teatro Almirante', 'Sala Pontón', 'Palacio del Puerto'][index % 3],
    days: 16 + index * 2,
    hour: 20 + (index % 3) / 2,
    sections: [theatre, club, arena][index % 3],
  })),
]
  .sort((one, other) => one.days - other.days)
  .map((show, index) => ({ sections: arena, salesOpenIn: -5, showId: id(1, index), ...show }));

const summary = (show) => ({
  showId: show.showId,
  title: show.title,
  venue: show.venue,
  startsAt: inDays(show.days, show.hour),
  salesOpenAt: inDays(show.salesOpenIn, 10),
  lowestPrice: euros(Math.min(...show.sections.map((section) => section.price))),
});

// Every place has its own id, as in the API
const sectionId = (show, index) => id(2, shows.indexOf(show) * 100 + index);
const seatsOf = (section, prefix) =>
  Array.from({ length: section.rows }, (_, row) => ({
    label: String.fromCharCode(65 + row),
    seats: Array.from({ length: section.seats }, (_, seat) => ({
      number: seat + 1,
      seatId: id(3, prefix * 10_000 + row * 100 + seat),
    })),
  }));
const rowsOf = (show, index) => seatsOf(show.sections[index], shows.indexOf(show) * 100 + index);

const details = (show) => ({
  showId: show.showId,
  title: show.title,
  venue: show.venue,
  startsAt: inDays(show.days, show.hour),
  salesPolicy: { maxTicketsPerBuyer: 4, salesOpenAt: inDays(show.salesOpenIn, 10) },
  sections: show.sections.map(({ kind, name, price, capacity }, index) => ({
    sectionId: sectionId(show, index),
    kind,
    name,
    capacity,
    price: euros(price),
    rows: rowsOf(show, index),
  })),
});

const availability = (show) => ({
  showId: show.showId,
  sections: show.sections.map(({ kind, capacity, left }, index) => ({
    sectionId: sectionId(show, index),
    available: left,
    unavailableSeatIds:
      kind === 'NUMBERED'
        ? rowsOf(show, index)
            .flatMap((row) => row.seats.map((seat) => seat.seatId))
            .slice(0, capacity - left)
        : [],
  })),
});

function page(params) {
  const search = (params.get('search') ?? '').toLowerCase();
  const start = Number(params.get('cursor') ?? 0);
  const end = start + Number(params.get('limit') ?? DEFAULT_LIMIT);
  const found = shows.filter(({ title, venue }) =>
    `${title} ${venue}`.toLowerCase().includes(search),
  );
  return {
    items: found.slice(start, end).map(summary),
    ...(end < found.length && { nextCursor: String(end) }),
  };
}

const failedBefore = new Set();

/** Fails the first time and works the next, so "Try again" has an end. */
function failsNow(key) {
  if (failedBefore.delete(key)) {
    return false;
  }
  failedBefore.add(key);
  return true;
}

function answer(url) {
  if (url.pathname === '/api/v1/shows') {
    const search = url.searchParams.get('search')?.toLowerCase();
    const fails = search === 'error' && failsNow('list');
    return { status: fails ? 500 : 200, body: page(url.searchParams), slow: search === 'slow' };
  }
  const [, showId, rest] = url.pathname.match(/^\/api\/v1\/shows\/([^/]+)(\/availability)?$/) ?? [];
  const show = shows.find((candidate) => candidate.showId === showId);
  if (!show) {
    return { status: 404 };
  }
  const kind = rest ? 'availability' : 'details';
  const fails = show.fails === kind && failsNow(showId);
  return {
    status: fails ? 500 : 200,
    body: rest ? availability(show) : details(show),
    slow: show.slow,
  };
}

createServer((request, response) => {
  const { status, body, slow } = answer(new URL(request.url, `http://${HOST}`));
  const ok = status === 200;
  setTimeout(
    () => {
      response.writeHead(status, {
        'Content-Type': ok ? 'application/json' : 'application/problem+json',
      });
      response.end(JSON.stringify(ok ? body : { status, title: 'Sample error' }));
    },
    slow ? SLOW_MS : 0,
  );
}).listen(PORT, HOST, () => console.log(`Sample shows at http://${HOST}:${PORT}/api/v1/shows`));
