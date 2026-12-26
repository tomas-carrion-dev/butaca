import { Location } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { fireEvent, screen } from '@testing-library/angular';
import { ChoosePlacesPage } from './choose-places-page';
import {
  address,
  aHold,
  answer,
  aShow,
  button,
  goTo,
  heading,
  HOLDS,
  http,
  logIn,
  openStep,
  press,
  refuse,
  requestTo,
  settle,
  SHOW,
  text,
} from './testing';

const quantity = () => screen.getByLabelText<HTMLInputElement>('How many places');

async function write(value: string): Promise<void> {
  fireEvent.input(quantity(), { target: { value } });
  fireEvent.blur(quantity());
  await settle();
}

const answerLeft = (available: number) =>
  answer(`${SHOW}/availability`, {
    showId: 'show-1',
    sections: [{ sectionId: 'floor', available, unavailableSeatIds: [] }],
  });

const answerAllowance = (remaining: number) =>
  answer(`${SHOW}/allowance`, { maxTicketsPerBuyer: 4, remaining });

async function openFloor(left = 212): Promise<void> {
  await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'floor' });
  await answer(SHOW, aShow());
  await answerLeft(left);
}

const placeHold = () => requestTo('POST', HOLDS);
const keyOf = (request: ReturnType<typeof placeHold>) =>
  request.request.headers.get('Idempotency-Key');

describe('ChoosePlacesPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: new Date('2026-12-24T20:44:18') });
    logIn.mockClear();
  });

  afterEach(() => {
    try {
      http().verify();
    } finally {
      vi.useRealTimers();
    }
  });

  it('holds the places and goes on to pay them, without itself in the history', async () => {
    await openFloor();
    const replaced = vi.spyOn(TestBed.inject(Location), 'replaceState');
    await answerAllowance(4);
    expect(heading()).toBe('How many places in Floor?');
    expect(text()).toContain('212 of 900 left');

    await press('One place more');
    await press('Hold 2 places for €76.00');

    const request = placeHold();
    expect(request.request.body).toEqual({ showId: 'show-1', sectionId: 'floor', quantity: 2 });
    expect(keyOf(request)).toMatch(/^[\da-f-]{36}$/);
    expect(button('Holding 2 places').getAttribute('aria-disabled')).toBe('true');
    request.flush(aHold());
    await settle();
    expect(address()).toBe('/holds/hold-1');
    expect(replaced).toHaveBeenCalledOnce();
  });

  it('changes the number with the buttons, never below 1, and says it', async () => {
    await openFloor();
    await answerAllowance(4);

    await press('One place fewer');
    expect(quantity().value).toBe('1');
    await press('One place more');

    expect(quantity().value).toBe('2');
    expect(screen.getByText('2 places').getAttribute('aria-live')).toBe('polite');
  });

  it.each(['', '0', '1.5'])('does not send "%s"', async (value) => {
    await openFloor();
    await answerAllowance(4);

    await write(value);
    await press('Hold places');

    expect(text()).toContain('Enter a whole number, from 1.');
    expect(document.activeElement).toBe(quantity());
  });

  describe('the limit of the buyer', () => {
    it('is asked once, and checked with every number', async () => {
      await openFloor();
      await answerAllowance(1);

      await write('3');
      expect(text()).toContain('You have bought or are holding 3 of the 4 tickets');
      expect(text()).toContain('Choose 1.');
      await press(/Hold 3 places/);

      await write('1');
      expect(quantity().hasAttribute('aria-invalid')).toBe(false);
    });

    it('does not stop the buyer when it did not load', async () => {
      await openFloor();
      await refuse(requestTo('GET', `${SHOW}/allowance`), 500);

      await press(/Hold 1 place/);

      placeHold().flush(aHold());
    });

    it('is said by the field too when the server refuses before the limit is known', async () => {
      await openFloor();
      await write('4');
      await press(/Hold 4 places/);

      await refuse(placeHold(), 422, {
        type: '/problems/purchase-limit-exceeded',
        maxTicketsPerBuyer: 4,
        remaining: 2,
      });

      expect(text()).toContain(
        'You have bought or are holding 2 of the 4 tickets that each buyer can have.',
      );
      expect(text()).toContain('Choose 2 or fewer.');
      expect(quantity().getAttribute('aria-invalid')).toBe('true');
      http().match(`${SHOW}/allowance`);
    });

    it('leaves nothing to choose when it is reached', async () => {
      await openFloor();
      await answerAllowance(0);

      expect(text()).toContain('You have reached the limit of 4 tickets for this show');
      expect(text()).toContain('what you are holding and have not paid yet');
      expect(screen.queryByRole('spinbutton')).toBeNull();
      expect(screen.queryByRole('button')).toBeNull();
    });

    it('leaves nothing to choose either when the server says that it is reached', async () => {
      await openFloor();
      await press(/Hold 1 place/);

      await refuse(placeHold(), 422, {
        type: '/problems/purchase-limit-exceeded',
        maxTicketsPerBuyer: 4,
        remaining: 0,
      });

      expect(text()).toContain('You have reached the limit of 4 tickets for this show');
      expect(text()).toContain('what you are holding and have not paid yet');
      http().match(`${SHOW}/allowance`);
    });
  });

  describe('trying again', () => {
    it('uses another key in another section', async () => {
      const [floor] = aShow().sections;
      const terrace = { ...floor, sectionId: 'terrace', name: 'Terrace' };
      await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'floor' });
      await answer(SHOW, aShow({ sections: [floor, terrace] }));
      await answerLeft(212);
      await answerAllowance(4);
      await press(/Hold 1 place/);
      const first = placeHold();
      await refuse(first, 503);

      await goTo({ sectionId: 'terrace' });
      expect(text()).not.toContain('No answer arrived');
      await press(/Hold 1 place/);

      const second = placeHold();
      second.flush(aHold());
      expect(keyOf(second)).not.toBe(keyOf(first));
    });

    it('keeps the key for the same number, and changes it for another one', async () => {
      await openFloor();
      await answerAllowance(4);
      await press(/Hold 1 place/);
      const first = placeHold();
      await refuse(first, 0);
      expect(text()).toContain('we do not know if the places are held');
      expect(screen.queryByRole('alert')).toBeNull();

      await press(/Hold 1 place/);
      const second = placeHold();
      await refuse(second, 504);
      await write('2');
      await press(/Hold 2 places/);
      const third = placeHold();
      third.flush(aHold());

      expect(keyOf(second)).toBe(keyOf(first));
      expect(keyOf(third)).not.toBe(keyOf(first));
    });

    it('sends one request with two clicks', async () => {
      await openFloor();
      await answerAllowance(4);

      button(/Hold 1 place/).click();
      button(/Hold 1 place/).click();
      await settle();

      placeHold().flush(aHold());
    });
  });

  it.each([
    ['not-enough-stock', {}, 'not enough places left. Choose fewer'],
    [
      'show-not-on-sale',
      { salesOpenAt: '2027-01-04T10:00:00' },
      'Come back on Monday 4 January, 10:00 GMT',
    ],
    ['sales-closed', {}, 'Sales are closed because the show has started'],
    ['request-in-progress', {}, 'Wait a few seconds and try again'],
    ['validation-failed', {}, 'Reload the page and choose again'],
  ])('explains %s', async (type, details, explanation) => {
    await openFloor();
    await answerAllowance(4);
    await press(/Hold 1 place/);

    await refuse(placeHold(), 409, { type: `/problems/${type}`, ...details });

    expect(screen.getByRole('alert').textContent.replace(/\s+/g, ' ')).toContain(explanation);
    if (type === 'not-enough-stock') {
      await answerLeft(0);
      expect(text()).toContain('Sold out');
    }
  });

  it('says that the section is gone', async () => {
    await openFloor();
    await answerAllowance(4);
    await press(/Hold 1 place/);

    await refuse(placeHold(), 404);

    expect(screen.getByRole('alert').textContent).toContain('no longer on sale');
  });

  it('offers to log in again when the session ended', async () => {
    await openFloor();
    await answerAllowance(4);
    await press(/Hold 1 place/);
    await refuse(placeHold(), 401);

    await press('Log in');

    expect(logIn).toHaveBeenCalledWith(address());
  });

  it('checks again a section that is sold out', async () => {
    await openFloor(0);
    expect(text()).toContain('Places come back when someone gives theirs up');
    // The form was there until the places left arrived
    http().match(`${SHOW}/allowance`);

    await press('Check again');
    await answerLeft(3);
    await answerAllowance(4);

    expect(text()).toContain('3 of 900 left');
    expect(quantity()).toBeTruthy();
  });

  it('lets the buyer go on when only the places left did not load', async () => {
    await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'floor' });
    await answer(SHOW, aShow());
    await answerAllowance(4);
    await refuse(requestTo('GET', `${SHOW}/availability`), 500);
    expect(quantity()).toBeTruthy();

    await press('Try again');
    await answerLeft(212);

    expect(text()).toContain('212 of 900 left');
  });

  it('has no form for a section that does not exist', async () => {
    await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'other' });
    await answer(SHOW, aShow());
    await answerLeft(212);

    expect(heading()).toBe('We could not find this section');
    const link = screen.getByRole('link', { name: 'See the sections of Los Faroles' });
    expect(link.getAttribute('href')).toBe('/shows/show-1');
    expect(screen.queryByRole('spinbutton')).toBeNull();
  });

  it('says that the show was not found', async () => {
    await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'floor' });
    await refuse(requestTo('GET', SHOW), 404);
    await refuse(requestTo('GET', `${SHOW}/availability`), 404);

    expect(heading()).toBe('We could not find this show');
    expect(TestBed.inject(Title).getTitle()).toBe('Not found | Butaca');
  });

  it('loads the show again after a failure', async () => {
    await openStep(ChoosePlacesPage, { showId: 'show-1', sectionId: 'floor' });
    expect(heading()).toBe('Loading the section');
    await refuse(requestTo('GET', `${SHOW}/availability`), 0);
    await refuse(requestTo('GET', SHOW), 0);
    expect(heading()).toBe('This show did not load');

    await press('Try again');
    await answer(SHOW, aShow());
    await answerLeft(212);
    await answerAllowance(4);

    expect(heading()).toBe('How many places in Floor?');
    expect(TestBed.inject(Title).getTitle()).toBe('Choose your places | Butaca');
  });
});
