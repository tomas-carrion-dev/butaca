import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { fireEvent, screen } from '@testing-library/angular';
import type { ShowSummary } from '../../core/api/butaca-v1';
import { ShowListPage } from './show-list-page';

const SERVER_ERROR = { status: 500, statusText: 'Server error' };

function aShow(title: string, changes: Partial<ShowSummary> = {}): ShowSummary {
  return {
    showId: `id-of-${title}`,
    title,
    venue: 'Teatro Almirante',
    startsAt: '2027-01-14T20:00:00',
    salesOpenAt: '2026-12-01T10:00:00',
    lowestPrice: { currency: 'EUR', minorUnits: 2400 },
    ...changes,
  };
}

@Component({ template: 'Another page' })
class AnotherPage {}

let finishSlowPage: (page: typeof AnotherPage) => void;

/** Lets the pending promises, effects and renders finish. */
const settle = () => vi.advanceTimersByTimeAsync(50);
const pauseTyping = () => vi.advanceTimersByTimeAsync(350);

async function open(url = '/'): Promise<void> {
  await RouterTestingHarness.create(url);
  // The harness does not listen to the back button by itself
  TestBed.inject(Router).setUpLocationChangeListener();
  await settle();
}

const http = () => TestBed.inject(HttpTestingController);
const address = () => TestBed.inject(Location).path();
const nextRequest = () => http().expectOne((request) => request.url === '/api/v1/shows');

async function answer(request: TestRequest, shows: ShowSummary[], nextCursor?: string) {
  request.flush({ items: shows, nextCursor });
  await settle();
}

async function fail(request: TestRequest): Promise<void> {
  request.flush(null, SERVER_ERROR);
  await settle();
}

const searchBox = () => screen.getByRole<HTMLInputElement>('searchbox', { name: 'Search shows' });
const type = (text: string) => fireEvent.input(searchBox(), { target: { value: text } });
const titles = () => screen.queryAllByRole('link').map((link) => link.textContent);
const announced = () => screen.getByRole('status').textContent.trim();

async function press(name: string): Promise<void> {
  screen.getByRole('button', { name }).click();
  await settle();
}

describe('ShowListPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: new Date('2026-12-24T12:00:00') });
    const slowPage = new Promise<typeof AnotherPage>((resolve) => (finishSlowPage = resolve));
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(
          [
            { path: '', component: ShowListPage },
            { path: 'slow', loadComponent: () => slowPage },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
  });

  afterEach(() => {
    try {
      http().verify();
    } finally {
      // Otherwise one failure would make the next tests fail too
      TestBed.resetTestingModule();
      vi.useRealTimers();
    }
  });

  describe('the list', () => {
    it('shows what each show is, when, where and from which price', async () => {
      await open();
      expect(announced()).toBe('Loading shows');

      await answer(nextRequest(), [aShow('Eleven Doors')]);

      const link = screen.getByRole('link', { name: 'Eleven Doors' });
      expect(link.getAttribute('href')).toBe('/shows/id-of-Eleven%20Doors');
      const entry = screen.getByRole('listitem').textContent.replace(/\s+/g, ' ');
      expect(entry).toContain('14 January');
      expect(entry).toMatch(/Thu 20:00 GMT/);
      expect(entry).toContain('Teatro Almirante');
      expect(entry).toContain('From €24.00');
      expect(entry).not.toContain('Sales open');
      expect(announced()).toBe('1 show');
    });

    it('says when the sales open, and keeps the price', async () => {
      await open();

      await answer(nextRequest(), [aShow('Later', { salesOpenAt: '2027-01-04T10:00:00' })]);

      const entry = screen.getByRole('listitem').textContent;
      expect(entry).toMatch(/Sales open Mon 4 Jan, 10:00 GMT/);
      expect(entry).toContain('€24.00');
    });

    it('adds the next page below, until there are no more', async () => {
      await open();
      const first = nextRequest();
      expect(first.request.params.keys()).toEqual([]);
      await answer(first, [aShow('One'), aShow('Two')], 'page-2');
      expect(announced()).toBe('First 2 shows');

      await press('Show more shows');
      expect(screen.getByRole('button', { name: 'Loading more shows' })).toBeTruthy();
      expect(titles()).toEqual(['One', 'Two']);
      const second = nextRequest();
      expect(second.request.params.get('cursor')).toBe('page-2');
      await answer(second, [aShow('Three')]);

      expect(titles()).toEqual(['One', 'Two', 'Three']);
      expect(announced()).toBe('3 shows');
      expect(screen.queryByRole('button')).toBeNull();
    });

    it('keeps the shows when the next page fails, and tries that page again', async () => {
      await open();
      await answer(nextRequest(), [aShow('One')], 'page-2');
      const button = screen.getByRole('button', { name: 'Show more shows' });
      button.focus();
      await press('Show more shows');

      await fail(nextRequest());

      expect(titles()).toEqual(['One']);
      expect(screen.getByRole('alert').textContent).toContain('could not load more shows');

      await press('Try again');
      expect(screen.queryByRole('alert')).toBeNull();
      expect(document.activeElement).toBe(button);
      const retried = nextRequest();
      expect(retried.request.params.get('cursor')).toBe('page-2');
      await answer(retried, [aShow('Two')]);

      expect(titles()).toEqual(['One', 'Two']);
    });

    it('says that there are no shows', async () => {
      await open();

      await answer(nextRequest(), []);

      expect(announced()).toContain('No shows on sale yet');
      expect(screen.queryByRole('button')).toBeNull();
    });

    it('explains that the first page failed, announces it each time and tries again', async () => {
      await open();
      await fail(nextRequest());
      expect(screen.getByRole('alert').textContent).toContain('could not load the shows');
      expect(announced()).toBe('');

      await press('Try again');
      expect(screen.queryByRole('alert')).toBeNull();
      await fail(nextRequest());
      expect(screen.getByRole('alert')).toBeTruthy();

      await press('Try again');
      await answer(nextRequest(), [aShow('One')]);

      expect(titles()).toEqual(['One']);
    });
  });

  describe('the search', () => {
    it('waits for a pause, and keeps the trimmed text in the address', async () => {
      await open();
      await answer(nextRequest(), [aShow('One')]);

      type('ja');
      await settle();
      type(' jazz ');
      await settle();
      expect(address()).toBe('');
      await pauseTyping();

      expect(address()).toBe('?search=jazz');
      expect(searchBox().value).toBe(' jazz ');
      const request = nextRequest();
      expect(request.request.params.get('search')).toBe('jazz');
      await answer(request, [aShow('Jazz trio')]);
      expect(titles()).toEqual(['Jazz trio']);
      expect(announced()).toBe('1 show for “jazz”');
    });

    it('cancels the previous request and shows only the last search', async () => {
      await open('/?search=ja');
      const previous = nextRequest();

      type('jazz');
      await pauseTyping();

      expect(previous.cancelled).toBe(true);
      await answer(nextRequest(), [aShow('Jazz trio')]);
      expect(titles()).toEqual(['Jazz trio']);
    });

    it('empties the list and starts from the first page when the search changes', async () => {
      await open();
      await answer(nextRequest(), [aShow('One')], 'page-2');
      await press('Show more shows');
      await answer(nextRequest(), [aShow('Two')], 'page-3');

      type('jazz');
      await pauseTyping();

      expect(titles()).toEqual([]);
      const request = nextRequest();
      expect(request.request.params.has('cursor')).toBe(false);
      await answer(request, [aShow('Jazz trio')]);
      expect(titles()).toEqual(['Jazz trio']);
    });

    it('fills the field from the address, and corrects it when going back', async () => {
      await open('/?search=jazz');
      await answer(nextRequest(), [aShow('Jazz trio')]);
      expect(searchBox().value).toBe('jazz');

      await TestBed.inject(Router).navigateByUrl('/');
      await settle();
      expect(searchBox().value).toBe('');
      await answer(nextRequest(), []);

      TestBed.inject(Location).back();
      await pauseTyping();

      expect(address()).toBe('?search=jazz');
      expect(searchBox().value).toBe('jazz');
      await answer(nextRequest(), [aShow('Jazz trio')]);
    });

    it('corrects the field when going back to a search that was typed', async () => {
      await open();
      await answer(nextRequest(), []);
      type('jazz');
      await pauseTyping();
      await answer(nextRequest(), []);
      await TestBed.inject(Router).navigateByUrl('/');
      await settle();
      await answer(nextRequest(), []);

      TestBed.inject(Location).back();
      await settle();

      expect(searchBox().value).toBe('jazz');
      await answer(nextRequest(), []);
    });

    it('keeps what is typed while the address changes', async () => {
      await open();
      await answer(nextRequest(), []);
      const router = TestBed.inject(Router);
      let typedDuringNavigation = false;
      router.events.subscribe(() => {
        if (!typedDuringNavigation) {
          typedDuringNavigation = true;
          type('jazz');
        }
      });

      type('ja');
      await vi.advanceTimersByTimeAsync(320);
      expect(typedDuringNavigation).toBe(true);
      expect(address()).toBe('?search=ja');
      expect(searchBox().value).toBe('jazz');
      const previous = nextRequest();
      await pauseTyping();

      expect(previous.cancelled).toBe(true);
      expect(address()).toBe('?search=jazz');
      await answer(nextRequest(), []);
    });

    it('does not cancel the visit to a show that was chosen before the pause', async () => {
      await open();
      await answer(nextRequest(), []);
      type('jazz');
      await settle();

      void TestBed.inject(Router).navigateByUrl('/slow');
      await pauseTyping();
      finishSlowPage(AnotherPage);
      await settle();

      expect(address()).toBe('/slow');
    });

    it('names the text without results, and clears it', async () => {
      await open('/?search=jazzz');
      await answer(nextRequest(), []);
      expect(announced()).toBe('No shows match “jazzz”');

      await press('Clear the search');

      expect(address()).toBe('');
      expect(searchBox().value).toBe('');
      expect(document.activeElement).toBe(searchBox());
      await answer(nextRequest(), [aShow('One')]);
      expect(titles()).toEqual(['One']);
    });

    it('does not send a text that the API rejects', async () => {
      await open();
      await answer(nextRequest(), []);

      type('a'.repeat(101));
      fireEvent.blur(searchBox());
      await pauseTyping();

      expect(address()).toBe('');
      expect(screen.getByText('Use 100 characters or fewer.')).toBeTruthy();
    });

    it.each([
      ['a repeated parameter', '/?search=a&search=b', null],
      ['a text that is too long', `/?search=${'a'.repeat(101)}`, 'a'.repeat(100)],
    ])('survives an address with %s', async (_, url, search) => {
      await open(url);

      const request = nextRequest();

      expect(request.request.params.get('search')).toBe(search);
      await answer(request, []);
    });
  });
});
