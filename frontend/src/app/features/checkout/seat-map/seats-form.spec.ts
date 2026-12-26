import { DeferBlockBehavior } from '@angular/core/testing';
import { fireEvent, screen, within } from '@testing-library/angular';
import type { ShowDetails } from '../../../core/api/butaca-v1';
import { ChoosePlacesPage } from '../choose-places-page';
import {
  address,
  aHold,
  answer,
  aShow,
  button,
  failDeferred,
  goTo,
  heading,
  HOLDS,
  http,
  leave,
  logIn,
  openStep,
  press,
  refuse,
  requestTo,
  seats,
  settle,
  SHOW,
  text,
} from '../testing';
import './seat-map';

const row = (label: string, ...numbers: number[]) => ({ label, seats: seats(label, ...numbers) });

function showWithSeats(): ShowDetails {
  const show = aShow();
  const [floor, circle] = show.sections;
  const price = { currency: 'EUR', minorUnits: 6400 };
  return {
    ...show,
    sections: [
      floor,
      { ...circle, price, rows: [row('E', 11, 12, 13, 14), row('F', 12, 13)] },
      { ...circle, price, sectionId: 'balcony', name: 'Balcony', rows: [row('A', 1, 2)] },
    ],
  };
}

const answerTaken = (...unavailableSeatIds: string[]) =>
  answer(`${SHOW}/availability`, {
    showId: 'show-1',
    sections: ['circle', 'balcony'].map((sectionId) => ({
      sectionId,
      available: 6 - unavailableSeatIds.length,
      unavailableSeatIds,
    })),
  });

async function openCircle({ remaining = 4, taken = [] as string[] } = {}): Promise<void> {
  await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'circle' });
  await answer(SHOW, showWithSeats());
  await answerTaken(...taken);
  await answer(`${SHOW}/allowance`, { maxTicketsPerBuyer: 4, remaining });
}

const seat = (name: string) => screen.getByRole('gridcell', { name: `Row ${name}` });
const selected = () =>
  screen
    .queryAllByRole('gridcell', { selected: true })
    .map((cell) => cell.getAttribute('aria-label'));
const summary = () => screen.getByRole('region', { name: 'Chosen seats' });
const removable = () =>
  within(summary())
    .queryAllByRole('button', { name: /^Remove/ })
    .map((remove) => remove.getAttribute('aria-label'));
const focused = () => document.activeElement?.getAttribute('aria-label');
const checkbox = (name: string) => screen.getByRole<HTMLInputElement>('checkbox', { name });
const error = () => screen.getByRole('alert').textContent.replace(/\s+/g, ' ').trim();

async function choose(...names: string[]): Promise<void> {
  for (const name of names) {
    seat(name).click();
    await settle();
  }
}

async function key(name: string, options: KeyboardEventInit = {}): Promise<boolean> {
  const notPrevented = fireEvent.keyDown(document.activeElement!, { key: name, ...options });
  await settle();
  return !notPrevented;
}

async function show(view: 'Map' | 'List'): Promise<void> {
  screen.getByRole('radio', { name: view }).click();
  await settle();
}

const showRow = async (position: number) => {
  const select = screen.getByRole<HTMLSelectElement>('combobox', { name: 'Row' });
  select.selectedIndex = position;
  fireEvent.change(select);
  await settle();
};

const scrollIntoView = vi.fn();

const placeHold = () => requestTo('POST', HOLDS);
const keyOf = (request: ReturnType<typeof placeHold>) =>
  request.request.headers.get('Idempotency-Key');

async function returnToTab(): Promise<void> {
  document.dispatchEvent(new Event('visibilitychange'));
  await settle();
}

const loseSeats = (...seatIds: string[]) =>
  refuse(placeHold(), 409, { type: '/problems/seats-unavailable', seatIds });

describe('SeatsForm', () => {
  beforeEach(() => {
    // jsdom does not implement it
    scrollIntoView.mockClear();
    HTMLElement.prototype.scrollIntoView = scrollIntoView;
    vi.useFakeTimers({ now: new Date('2026-12-24T20:44:18') });
    logIn.mockClear();
  });

  afterEach(() => {
    Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
    vi.restoreAllMocks();
    try {
      http().verify();
    } finally {
      vi.useRealTimers();
    }
  });

  it('holds the chosen seats and goes on to pay them', async () => {
    await openCircle();
    expect(heading()).toBe('Which seats in Circle?');
    expect(text()).toContain('€64.00 per seat');
    expect(text()).toContain('No seats chosen');

    await choose('F, seat 12', 'E, seat 12');
    expect(removable()).toEqual(['Remove row E, seat 12', 'Remove row F, seat 12']);
    expect(text()).toContain('2 seats €128.00');
    await press('Hold 2 seats for €128.00');

    const request = placeHold();
    expect(request.request.body).toEqual({
      showId: 'show-1',
      sectionId: 'circle',
      seatIds: ['E12', 'F12'],
    });
    expect(button('Holding 2 seats').getAttribute('aria-disabled')).toBe('true');
    request.flush(aHold());
    await settle();
    expect(address()).toBe('/holds/hold-1');
  });

  it('sends one request with two clicks', async () => {
    await openCircle();
    await choose('E, seat 12');

    button(/^Hold 1 seat/).click();
    button(/^Hold 1 seat/).click();
    await settle();

    placeHold().flush(aHold());
  });

  describe('the map', () => {
    it('says the name of each seat, if it is chosen and if it is taken', async () => {
      await openCircle({ taken: ['E13'] });
      await choose('E, seat 12');

      const grid = screen.getByRole('grid', { name: 'Seats in Circle' });
      expect(grid.getAttribute('aria-multiselectable')).toBe('true');
      expect(within(grid).getByRole('rowheader', { name: 'Row E' })).toBeTruthy();
      expect(selected()).toEqual(['Row E, seat 12']);
      expect(seat('E, seat 13, taken').getAttribute('aria-disabled')).toBe('true');
      expect(seat('E, seat 12').hasAttribute('aria-disabled')).toBe(false);
    });

    it('is one stop for Tab, and the arrows reach every seat', async () => {
      await openCircle({ taken: ['E12'] });
      const stops = () => document.querySelectorAll('[role=gridcell][tabindex="0"]');
      expect(stops()).toHaveLength(1);
      seat('E, seat 11').focus();

      const path: (string | null | undefined)[] = [];
      for (const name of ['ArrowRight', 'End', 'ArrowRight', 'ArrowDown', 'ArrowUp', 'Home']) {
        expect(await key(name)).toBe(true);
        path.push(focused());
      }
      await key('ArrowUp');

      expect(path).toEqual([
        'Row E, seat 12, taken',
        'Row E, seat 14',
        'Row E, seat 14',
        'Row F, seat 13',
        'Row E, seat 12, taken',
        'Row E, seat 11',
      ]);
      expect(focused()).toBe('Row E, seat 11');
      expect(stops()).toHaveLength(1);
      expect(stops()[0]).toBe(document.activeElement);
    });

    it('asks the browser to show the whole seat that gets the focus', async () => {
      await openCircle();
      seat('E, seat 11').focus();

      await key('ArrowRight');

      expect(scrollIntoView.mock.contexts).toEqual([seat('E, seat 12')]);
      expect(scrollIntoView).toHaveBeenCalledWith({ block: 'nearest', inline: 'nearest' });
    });

    it('chooses with Space and Enter, once while the key is down', async () => {
      await openCircle();
      seat('E, seat 11').focus();

      await key(' ');
      await key(' ', { repeat: true });
      expect(selected()).toEqual(['Row E, seat 11']);
      await key('Enter');

      expect(selected()).toEqual([]);
    });

    it('leaves the other keys to the browser', async () => {
      await openCircle();
      seat('E, seat 11').focus();

      expect(await key('ArrowLeft', { altKey: true })).toBe(false);
      expect(await key('a')).toBe(false);
      fireEvent.keyDown(screen.getByRole('grid'), { key: 'ArrowRight' });
      screen.getByRole('rowheader', { name: 'Row E' }).click();

      expect(focused()).toBe('Row E, seat 11');
      expect(selected()).toEqual([]);
    });

    it('does not choose a taken seat', async () => {
      await openCircle({ taken: ['E13'] });

      await choose('E, seat 13, taken');

      expect(selected()).toEqual([]);
      expect(text()).toContain('No seats chosen');
    });

    it('offers the list when it does not load', async () => {
      await openStep(
        ChoosePlacesPage,
        { showId: 'show-1', sectionId: 'circle' },
        { deferred: DeferBlockBehavior.Manual },
      );
      await answer(SHOW, showWithSeats());
      await answerTaken();
      await answer(`${SHOW}/allowance`, { maxTicketsPerBuyer: 4, remaining: 4 });
      expect(text()).toContain('Loading the map');
      await failDeferred();
      expect(error()).toContain('The map did not load');
      expect(text()).not.toContain('Taken');

      await press('Choose from the list');
      checkbox('Seat 12').click();
      await settle();

      expect(button('Hold 1 seat for €64.00')).toBeTruthy();
    });
  });

  describe('the list', () => {
    it('has the same seats and the same selection as the map', async () => {
      await openCircle({ taken: ['F13'] });
      await choose('E, seat 12');

      await show('List');
      expect(checkbox('Seat 12').checked).toBe(true);
      expect(screen.getByRole('group', { name: 'Row E' })).toBeTruthy();
      await showRow(1);
      expect(screen.getByRole<HTMLOptionElement>('option', { selected: true }).text).toBe(
        'F, 1 free',
      );
      expect(checkbox('Seat 13, taken').disabled).toBe(true);
      checkbox('Seat 12').click();
      await settle();
      expect(checkbox('Seat 12').checked).toBe(true);

      await show('Map');
      expect(selected()).toEqual(['Row E, seat 12', 'Row F, seat 12']);
    });

    it('does not check a box over the limit', async () => {
      await openCircle({ remaining: 1 });
      await show('List');
      checkbox('Seat 11').click();
      await settle();

      checkbox('Seat 12').click();
      await settle();

      expect(checkbox('Seat 12').checked).toBe(false);
      expect(checkbox('Seat 11').checked).toBe(true);
      expect(error()).toContain('You can choose 1 seat. Take it out first.');
    });
  });

  describe('the limit of the buyer', () => {
    it('is what the buyer has left, and is said each time', async () => {
      await openCircle({ remaining: 2 });
      await choose('E, seat 11', 'E, seat 12', 'E, seat 13');
      expect(selected()).toHaveLength(2);
      expect(error()).toContain('You can choose up to 2 seats. Take one out first.');
      const first = screen.getByRole('alert');

      await choose('E, seat 14');
      expect(screen.getByRole('alert')).not.toBe(first);

      await choose('E, seat 11', 'E, seat 14');
      expect(selected()).toEqual(['Row E, seat 12', 'Row E, seat 14']);
      expect(screen.queryByRole('alert')).toBeNull();
    });

    it('is the one of the show when what is left did not load', async () => {
      await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'circle' });
      await answer(SHOW, showWithSeats());
      await answerTaken();
      await refuse(requestTo('GET', `${SHOW}/allowance`), 500);

      await choose('E, seat 11', 'E, seat 12', 'E, seat 13', 'E, seat 14', 'F, seat 12');

      expect(selected()).toHaveLength(4);
      expect(error()).toContain('You can choose up to 4 seats.');
    });

    it('can be another one for the server, which keeps the selection', async () => {
      await openCircle();
      await choose('E, seat 11', 'E, seat 12', 'E, seat 13');
      await press(/^Hold 3 seats/);

      await refuse(placeHold(), 422, {
        type: '/problems/purchase-limit-exceeded',
        maxTicketsPerBuyer: 4,
        remaining: 2,
      });

      expect(error()).toContain('You have bought or are holding 2 of the 4 tickets');
      expect(error()).toContain('Choose 2 or fewer.');
      expect(selected()).toHaveLength(3);
      await choose('E, seat 14');
      expect(error()).toContain('You can choose up to 2 seats.');
    });

    it('is the one that the server says now', async () => {
      await openCircle();
      await choose('E, seat 11');
      await press(/^Hold 1 seat/);

      await refuse(placeHold(), 422, {
        type: '/problems/purchase-limit-exceeded',
        maxTicketsPerBuyer: 2,
        remaining: 0,
      });

      expect(text()).toContain('You have reached the limit of 2 tickets');
    });

    it('leaves nothing to choose when it is reached', async () => {
      await openCircle({ remaining: 0 });

      expect(text()).toContain('You have reached the limit of 4 tickets for this show');
      expect(text()).toContain('what you are holding and have not paid yet');
      expect(screen.queryByRole('grid')).toBeNull();
      expect(screen.queryByRole('button')).toBeNull();
    });
  });

  describe('taking a seat out from the summary', () => {
    it('moves the focus to the next one, and then to the count', async () => {
      await openCircle();
      await choose('E, seat 11', 'E, seat 12', 'E, seat 13');

      for (const [name, next] of [
        ['Remove row E, seat 12', 'Remove row E, seat 13'],
        ['Remove row E, seat 13', 'Remove row E, seat 11'],
      ]) {
        button(name).focus();
        await press(name);
        expect(focused()).toBe(next);
      }
      await press('Remove row E, seat 11');

      expect(document.activeElement?.textContent.trim()).toBe('No seats chosen');
      expect(selected()).toEqual([]);
    });
  });

  describe('losing a seat', () => {
    it('keeps the others, explains it and holds what is left with another key', async () => {
      await openCircle();
      await choose('E, seat 12', 'E, seat 13');
      await press(/^Hold 2 seats/);
      const first = placeHold();
      await refuse(first, 409, { type: '/problems/seats-unavailable', seatIds: ['E12'] });

      const news =
        'Row E, seat 12 is no longer available. Row E, seat 13 is still selected, but not held yet.';
      expect(error()).toContain(news);
      expect(seat('E, seat 12, taken')).toBeTruthy();
      await answerTaken('E12');
      expect(error()).toContain(news);
      expect(selected()).toEqual(['Row E, seat 13']);

      await press('Hold 1 seat for €64.00');
      expect(error()).toContain(news);
      const second = placeHold();
      expect(second.request.body).toMatchObject({ seatIds: ['E13'] });
      expect(keyOf(second)).not.toBe(keyOf(first));
      second.flush(aHold());
    });

    it('is explained too when the buyer returns to the tab', async () => {
      await openCircle();
      await choose('E, seat 12', 'E, seat 13', 'F, seat 12');

      await returnToTab();
      await answerTaken('E12', 'E13');

      expect(error()).toContain(
        'Row E, seats 12 and 13 are no longer available. Row F, seat 12 is still selected',
      );
      await choose('E, seat 11');
      expect(screen.queryByRole('alert')).toBeNull();
    });

    it('is explained when an older availability, where it was free, arrives before', async () => {
      await openCircle();
      await choose('E, seat 12', 'E, seat 13');
      await returnToTab();
      const older = requestTo('GET', `${SHOW}/availability`);
      await press(/^Hold 2 seats/);
      older.flush({
        showId: 'show-1',
        sections: [{ sectionId: 'circle', available: 6, unavailableSeatIds: [] }],
      });
      await settle();

      await loseSeats('E12');

      expect(error()).toContain('Row E, seat 12 is no longer available.');
      expect(selected()).toEqual(['Row E, seat 13']);
      await answerTaken('E12');
    });

    it('asks to choose again when none is left, and does not lose the focus', async () => {
      await openCircle();
      await choose('E, seat 12');
      button(/^Hold 1 seat/).focus();
      await press(/^Hold 1 seat/);

      await loseSeats('E12');

      expect(error()).toContain('Row E, seat 12 is no longer available. Choose again.');
      expect(document.activeElement?.textContent.trim()).toBe('No seats chosen');
      await answerTaken('E12');
    });

    it('does not ask while the tab is hidden', async () => {
      await openCircle();
      vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');

      await returnToTab();

      http().expectNone(`${SHOW}/availability`);
    });
  });

  describe('without an answer', () => {
    it('only lets the buyer try the same again, and never shows the seats as taken', async () => {
      await openCircle();
      await choose('E, seat 12', 'E, seat 13');
      // It was asked before the hold, and it can arrive after it
      await returnToTab();
      const late = requestTo('GET', `${SHOW}/availability`);
      await press(/^Hold 2 seats/);
      const first = placeHold();
      late.flush({
        showId: 'show-1',
        sections: [{ sectionId: 'circle', available: 4, unavailableSeatIds: ['E12', 'E13'] }],
      });
      await settle();
      await refuse(first, 0);

      expect(text()).toContain('we do not know if the seats are held');
      expect(screen.queryByRole('alert')).toBeNull();
      await returnToTab();
      http().expectNone(`${SHOW}/availability`);
      await choose('E, seat 14', 'E, seat 12');
      await press('Remove row E, seat 13');
      await show('List');
      expect(checkbox('Seat 14').disabled).toBe(true);
      await show('Map');
      expect(screen.getByRole('grid').getAttribute('aria-disabled')).toBe('true');
      expect(selected()).toEqual(['Row E, seat 12', 'Row E, seat 13']);
      expect(text()).not.toContain('taken');

      await press('Try again');
      const second = placeHold();
      expect(keyOf(second)).toBe(keyOf(first));
      expect(second.request.body).toEqual(first.request.body);
      second.flush(aHold());
      await settle();
      expect(address()).toBe('/holds/hold-1');
    });

    it('still offers to try again when nothing is left for the buyer', async () => {
      await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'circle' });
      await answer(SHOW, showWithSeats());
      await answerTaken();
      await choose('E, seat 12');
      await press(/^Hold 1 seat/);
      await refuse(placeHold(), 0);

      // It counts the hold whose answer was lost
      await answer(`${SHOW}/allowance`, { maxTicketsPerBuyer: 4, remaining: 0 });
      await press('Try again');

      placeHold().flush(aHold());
      await settle();
      expect(address()).toBe('/holds/hold-1');
    });

    it('goes on not knowing until the server says it', async () => {
      await openCircle();
      await choose('E, seat 12');
      await press(/^Hold 1 seat/);
      await refuse(placeHold(), 503);

      await press('Try again');
      await refuse(placeHold(), 401);
      expect(text()).toContain('Your session ended');
      await press('Try again');
      await refuse(placeHold(), 409, { type: '/problems/request-in-progress' });
      expect(error()).toContain('still working on your previous request');
      await press('Try again');
      await loseSeats('E12');

      expect(error()).toContain('Row E, seat 12 is no longer available');
      await answerTaken('E12');
      await choose('E, seat 13');
      expect(button('Hold 1 seat for €64.00')).toBeTruthy();
    });

    it('stops when the buyer leaves the page', async () => {
      await openCircle();
      await choose('E, seat 12');
      await press(/^Hold 1 seat/);
      const request = placeHold();

      leave();

      expect(request.cancelled).toBe(true);
    });
  });

  it.each([
    [409, { type: '/problems/sales-closed' }, 'Sales are closed because the show has started'],
    [404, {}, 'This section is no longer on sale'],
  ])('explains the answer %s, and lets the buyer change the seats', async (status, body, why) => {
    await openCircle();
    await choose('E, seat 12');
    await press(/^Hold 1 seat/);

    await refuse(placeHold(), status, body);

    expect(error()).toContain(why);
    const first = screen.getByRole('alert');
    await press(/^Hold 1 seat/);
    expect(screen.queryByRole('alert')).toBeNull();
    await refuse(placeHold(), status, body);
    expect(screen.getByRole('alert')).not.toBe(first);
    await choose('E, seat 13');
    expect(screen.queryByRole('alert')).toBeNull();
    expect(selected()).toHaveLength(2);
  });

  it('starts empty in another section, also with an answer on its way', async () => {
    await openCircle();
    await choose('E, seat 12');
    await press(/^Hold 1 seat/);
    const request = placeHold();

    await goTo({ sectionId: 'balcony' });
    expect(heading()).toBe('Which seats in Balcony?');
    expect(selected()).toEqual([]);
    expect(text()).toContain('No seats chosen');
    await refuse(request, 0);
    expect(text()).not.toContain('No answer arrived');

    await choose('A, seat 2');
    expect(button('Hold 1 seat for €64.00')).toBeTruthy();
    await goTo({ sectionId: 'circle' });
    expect(selected()).toEqual([]);
  });

  it('does not mix an answer with a later request for the same seats', async () => {
    await openCircle();
    await choose('E, seat 12');
    await press(/^Hold 1 seat/);
    const first = placeHold();
    await goTo({ sectionId: 'balcony' });
    await goTo({ sectionId: 'circle' });
    await choose('E, seat 12');

    await refuse(first, 0);

    expect(text()).not.toContain('No answer arrived');
    expect(button(/^Hold 1 seat/)).toBeTruthy();
  });

  it('goes to the hold also from another section, because its time is running', async () => {
    await openCircle();
    await choose('E, seat 12');
    await press(/^Hold 1 seat/);
    const request = placeHold();
    await goTo({ sectionId: 'balcony' });

    request.flush(aHold());
    await settle();

    expect(address()).toBe('/holds/hold-1');
  });

  describe('the free seats', () => {
    it('are needed to choose, and can be asked again', async () => {
      await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'circle' });
      await answer(SHOW, showWithSeats());
      expect(screen.getByRole('status').textContent).toBe('Loading the seats');
      await refuse(requestTo('GET', `${SHOW}/availability`), 0);
      expect(error()).toContain('We could not check which seats are free.');
      expect(screen.queryByRole('grid')).toBeNull();

      await press('Try again');
      await answerTaken('E12');
      await answer(`${SHOW}/allowance`, { maxTicketsPerBuyer: 4, remaining: 4 });

      expect(seat('E, seat 12, taken')).toBeTruthy();
    });

    it('stay as they were when a later check fails', async () => {
      await openCircle({ taken: ['E12'] });
      await choose('E, seat 13');

      await returnToTab();
      await refuse(requestTo('GET', `${SHOW}/availability`), 500);

      expect(error()).toContain('We could not check which seats are free.');
      expect(seat('E, seat 12, taken')).toBeTruthy();
      expect(selected()).toEqual(['Row E, seat 13']);
    });

    it('can be none, and then the section is sold out', async () => {
      await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'circle' });
      await answer(SHOW, showWithSeats());
      await answerTaken('E11', 'E12', 'E13', 'E14', 'F12', 'F13');
      http().match(`${SHOW}/allowance`);

      expect(text()).toContain('Numbered seats');
      expect(text()).toContain('Sold out');
      expect(button('Check again')).toBeTruthy();
    });
  });

  it('moves the page when the summary covers the seat that has the focus', async () => {
    await openCircle();
    const scroll = vi.spyOn(window, 'scrollBy').mockImplementation(() => undefined);
    const box = (top: number, bottom: number) => ({ top, bottom }) as DOMRect;
    vi.spyOn(summary(), 'getBoundingClientRect').mockReturnValue(box(500, 700));
    const [above, below] = [seat('E, seat 11'), seat('F, seat 12')];
    vi.spyOn(above, 'getBoundingClientRect').mockReturnValue(box(300, 332));
    vi.spyOn(below, 'getBoundingClientRect').mockReturnValue(box(510, 542));

    above.focus();
    await settle();
    expect(scroll).not.toHaveBeenCalled();
    below.focus();
    await settle();

    expect(scroll).toHaveBeenCalledWith(0, 42);
  });
});
