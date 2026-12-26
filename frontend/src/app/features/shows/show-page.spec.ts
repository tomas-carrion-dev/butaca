import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { render, screen } from '@testing-library/angular';
import type { SectionDetails, ShowDetails } from '../../core/api/butaca-v1';
import { ShowPage } from './show-page';

const SHOW = '/api/v1/shows/show-1';
const AVAILABILITY = `${SHOW}/availability`;

const circle: SectionDetails = {
  sectionId: 'circle',
  kind: 'NUMBERED',
  name: 'Circle',
  capacity: 320,
  price: { currency: 'EUR', minorUnits: 6400 },
  rows: ['A', 'B'].map((label) => ({ label, seats: [] })),
};
const floor: SectionDetails = {
  sectionId: 'floor',
  kind: 'GENERAL_ADMISSION',
  name: 'Floor',
  capacity: 900,
  price: { currency: 'EUR', minorUnits: 3850 },
  rows: [],
};

function aShow(changes: Partial<ShowDetails> = {}): ShowDetails {
  return {
    showId: 'show-1',
    title: 'Los Faroles',
    venue: 'Palacio del Puerto',
    startsAt: '2027-01-30T21:00:00',
    salesPolicy: { maxTicketsPerBuyer: 4, salesOpenAt: '2026-12-01T10:00:00' },
    sections: [circle, floor],
    ...changes,
  };
}

const http = () => TestBed.inject(HttpTestingController);
const settle = () => vi.advanceTimersByTimeAsync(50);

async function open(showId = 'show-1'): Promise<void> {
  await render(ShowPage, {
    inputs: { showId },
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
  });
}

async function answer(url: string, body: object): Promise<void> {
  http().expectOne(url).flush(body);
  await settle();
}

async function fail(url: string, status: number): Promise<void> {
  http().expectOne(url).flush(null, { status, statusText: 'Failed' });
  await settle();
}

const answerLeft = (left: Record<string, number>) =>
  answer(AVAILABILITY, {
    showId: 'show-1',
    sections: Object.entries(left).map(([sectionId, available]) => ({
      sectionId,
      available,
      unavailableSeatIds: [],
    })),
  });

async function tryAgain(): Promise<void> {
  screen.getByRole('button', { name: 'Try again' }).click();
  await settle();
}

const section = (index: number) =>
  [...screen.getAllByRole('listitem')[index].querySelectorAll('h2, p')].map((line) =>
    line.textContent.trim(),
  );
const text = () => document.body.textContent.replace(/\s+/g, ' ');

describe('ShowPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: new Date('2026-12-24T12:00:00') });
  });

  afterEach(() => {
    try {
      http().verify();
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows the date, the place, the limit and both kinds of section', async () => {
    await open();
    expect(screen.getByRole('status').textContent).toBe('Loading the show');

    await answer(SHOW, aShow());
    await answerLeft({ circle: 47, floor: 212 });

    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Los Faroles');
    expect(text()).toMatch(/Saturday 30 January 2027, 21:00 GMT/);
    expect(text()).toContain('Palacio del Puerto');
    expect(text()).toContain('Up to 4 tickets each, counting all sections');
    expect(section(0)).toEqual([
      'Circle',
      '2 rows of numbered seats',
      '47 of 320 left',
      '€64.00 per seat',
    ]);
    expect(section(1)).toEqual([
      'Floor',
      'Standing, no assigned place',
      '212 of 900 left',
      '€38.50 per place',
    ]);
    expect(TestBed.inject(Title).getTitle()).toBe('Los Faroles | Butaca');
  });

  it('leads to the seats and to the tickets only where there is something to buy', async () => {
    const terrace = { ...floor, sectionId: 'terrace', name: 'Terrace' };
    await open();
    await answer(SHOW, aShow({ sections: [circle, floor, terrace] }));
    expect(screen.queryByRole('link')).toBeNull();

    await answerLeft({ circle: 47, floor: 212, terrace: 0 });

    const links = screen
      .getAllByRole('link')
      .map((link) => [link.getAttribute('aria-label'), link.getAttribute('href')]);
    expect(links).toEqual([
      ['Choose seats in Circle', '/shows/show-1/sections/circle'],
      ['Get tickets for Floor', '/shows/show-1/sections/floor'],
    ]);
  });

  it('counts one row and one ticket in singular', async () => {
    await open();
    await answer(
      SHOW,
      aShow({
        salesPolicy: { maxTicketsPerBuyer: 1, salesOpenAt: '2026-12-01T10:00:00' },
        sections: [{ ...circle, rows: circle.rows.slice(1) }],
      }),
    );
    await answerLeft({ circle: 1 });

    expect(text()).toContain('Up to 1 ticket each');
    expect(section(0)).toContain('1 row of numbered seats');
  });

  it('marks only the section that is sold out', async () => {
    await open();
    await answer(SHOW, aShow());
    await answerLeft({ circle: 0, floor: 212 });

    expect(section(0)).toEqual(['Circle', '2 rows of numbered seats', 'Sold out']);
    expect(section(1)).toContain('212 of 900 left');
    expect(text()).not.toContain('Places can come back');
  });

  it('says once that the whole show is sold out, and that places can come back', async () => {
    await open();
    await answer(SHOW, aShow());
    await answerLeft({ circle: 0, floor: 0 });

    expect(screen.getAllByText(/Places can come back if a hold expires/)).toHaveLength(1);
  });

  it('shows everything else when only the availability fails, and asks for it again', async () => {
    await open();
    await answer(SHOW, aShow());
    await fail(AVAILABILITY, 500);

    expect(screen.getByRole('alert').textContent).toContain('how many places are left');
    expect(section(0)).toEqual(['Circle', '2 rows of numbered seats', '€64.00 per seat']);

    await tryAgain();
    await answerLeft({ circle: 47, floor: 212 });

    expect(screen.queryByRole('alert')).toBeNull();
    expect(section(0)).toContain('47 of 320 left');
  });

  it.each([
    ['does not exist', 404],
    ['has an id that is not valid', 400],
  ])('says that a show was not found when it %s', async (_, status) => {
    await open();
    await fail(SHOW, status);
    await fail(AVAILABILITY, status);

    expect(screen.getByRole('heading', { name: 'We could not find this show' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'See all the shows' }).getAttribute('href')).toBe('/');
    expect(screen.queryByRole('button')).toBeNull();
    expect(TestBed.inject(Title).getTitle()).toBe('Show not found | Butaca');
  });

  it('tells a lost connection from a missing show, and asks again for what failed', async () => {
    await open();
    http().expectOne(SHOW).error(new ProgressEvent('error'));
    http().expectOne(AVAILABILITY).error(new ProgressEvent('error'));
    await settle();
    expect(screen.getByRole('alert').textContent).toContain('could not load the show');
    expect(screen.queryByText('We could not find this show')).toBeNull();

    await tryAgain();
    await answer(SHOW, aShow());
    await answerLeft({ circle: 47, floor: 212 });

    expect(section(0)).toContain('47 of 320 left');
  });

  it('does not ask again for the availability that did arrive', async () => {
    await open();
    await fail(SHOW, 500);
    await answerLeft({ circle: 47, floor: 212 });

    await tryAgain();
    await answer(SHOW, aShow());

    expect(section(0)).toContain('47 of 320 left');
  });

  it('says when the sales open', async () => {
    await open();
    await answer(
      SHOW,
      aShow({ salesPolicy: { maxTicketsPerBuyer: 4, salesOpenAt: '2027-01-04T10:00:00' } }),
    );
    await answerLeft({ circle: 320, floor: 900 });

    expect(text()).toMatch(/Sales open Monday 4 January, 10:00 GMT/);
    expect(screen.queryByRole('link')).toBeNull();
  });

  it('says that the sales are closed from the moment it starts, even without places', async () => {
    await open();
    await answer(SHOW, aShow({ startsAt: '2026-12-24T12:00:00' }));
    await answerLeft({ circle: 0, floor: 3 });
    expect(screen.queryByRole('link')).toBeNull();

    expect(text()).toContain('Sales are closed');
    expect(text()).not.toContain('Places can come back');
  });

  it('keeps an id from the address inside its part of the path', async () => {
    await open('../orders');

    await fail('/api/v1/shows/..%2Forders', 404);
    await fail('/api/v1/shows/..%2Forders/availability', 404);
  });
});
