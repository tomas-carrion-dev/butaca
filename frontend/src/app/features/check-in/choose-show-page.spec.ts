import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { fireEvent, render, screen } from '@testing-library/angular';
import type { ShowSummary } from '../../core/api/butaca-v1';
import { ChooseShowPage } from './choose-show-page';

const aShow = (title: string): ShowSummary => ({
  showId: `id-of-${title}`,
  title,
  venue: 'Teatro Almirante',
  startsAt: '2027-01-14T20:00:00',
  salesOpenAt: '2026-12-01T10:00:00',
  lowestPrice: { currency: 'EUR', minorUnits: 2400 },
});

const settle = () => vi.advanceTimersByTimeAsync(50);
const pauseTyping = () => vi.advanceTimersByTimeAsync(350);
const http = () => TestBed.inject(HttpTestingController);
const nextRequest = () => http().expectOne((request) => request.url === '/api/v1/shows');
const announced = () => screen.getByRole('status').textContent.trim();
const type = (text: string) =>
  fireEvent.input(screen.getByRole('searchbox', { name: 'Search shows' }), {
    target: { value: text },
  });

async function answer(request: TestRequest, titles: string[], nextCursor?: string) {
  request.flush({ items: titles.map(aShow), nextCursor });
  await settle();
}

async function press(name: string): Promise<void> {
  screen.getByRole('button', { name }).click();
  await settle();
}

describe('ChooseShowPage', () => {
  beforeEach(async () => {
    vi.useFakeTimers();
    await render(ChooseShowPage, {
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    await settle();
  });

  afterEach(() => {
    try {
      http().verify();
    } finally {
      TestBed.resetTestingModule();
      vi.useRealTimers();
    }
  });

  it('leads to the check-in of each show, and says when and where it is', async () => {
    expect(announced()).toBe('Loading shows');

    await answer(nextRequest(), ['Eleven Doors']);

    const link = screen.getByRole('link', { name: 'Eleven Doors' });
    expect(link.getAttribute('href')).toBe('/check-in/id-of-Eleven%20Doors');
    const row = screen.getByRole('listitem').textContent.replace(/\s+/g, ' ');
    expect(row).toMatch(/Thu 14 Jan, 20:00 GMT\S*, Teatro Almirante/);
    expect(announced()).toBe('1 show');
  });

  it('says that a show that started is not in the list', async () => {
    await answer(nextRequest(), []);

    expect(screen.getByText(/A show leaves this list when it starts/)).toBeTruthy();
    expect(announced()).toBe('No shows to check in');
  });

  it('searches when the person stops typing', async () => {
    await answer(nextRequest(), ['Eleven Doors', 'Low Tide']);

    type('ti');
    type(' tide ');
    await pauseTyping();
    const request = nextRequest();
    expect(request.request.params.get('search')).toBe('tide');
    await answer(request, []);

    expect(announced()).toBe('No shows match “tide”');
  });

  it('does not send a search that the API rejects', async () => {
    await answer(nextRequest(), ['Eleven Doors']);

    type('x'.repeat(101));
    await pauseTyping();

    http().expectNone(() => true);
  });

  it('adds the next page', async () => {
    await answer(nextRequest(), ['Eleven Doors'], 'page-2');
    expect(announced()).toBe('First 1 show');

    await press('Show more shows');
    expect(screen.getByRole('button', { name: 'Loading more shows' })).toBeTruthy();
    await answer(nextRequest(), ['Low Tide']);

    expect(screen.getAllByRole('link').map((link) => link.textContent)).toEqual([
      'Eleven Doors',
      'Low Tide',
    ]);
    expect(announced()).toBe('2 shows');
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('keeps the list, the button and its focus when the next page fails', async () => {
    await answer(nextRequest(), ['Eleven Doors'], 'page-2');
    const button = screen.getByRole('button', { name: 'Show more shows' });
    button.focus();
    await press('Show more shows');

    nextRequest().flush(null, { status: 503, statusText: 'Unavailable' });
    await settle();
    expect(screen.getByRole('alert').textContent).toContain('could not load more shows');
    expect(screen.getByRole('link', { name: 'Eleven Doors' })).toBeTruthy();

    await press('Try again');
    expect(screen.queryByRole('alert')).toBeNull();
    await answer(nextRequest(), ['Low Tide'], 'page-3');

    expect(document.activeElement).toBe(button);
    expect(announced()).toBe('First 2 shows');
  });

  it('says that the list failed and asks again', async () => {
    nextRequest().flush(null, { status: 503, statusText: 'Unavailable' });
    await settle();
    expect(screen.getByRole('alert').textContent).toContain('could not load the shows');
    expect(announced()).toBe('');

    await press('Try again');
    await answer(nextRequest(), ['Eleven Doors']);

    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.getByRole('link', { name: 'Eleven Doors' })).toBeTruthy();
  });
});
