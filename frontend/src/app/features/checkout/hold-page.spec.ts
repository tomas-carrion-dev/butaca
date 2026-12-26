import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { fireEvent, screen } from '@testing-library/angular';
import type { HoldDetails, OrderDetails } from '../../core/api/butaca-v1';
import { HoldPage } from './hold-page';
import {
  address,
  aHold,
  anOrder,
  answer,
  aShow,
  button,
  goTo,
  heading,
  HOLD,
  http,
  leave,
  logIn,
  openStep,
  ORDERS,
  press,
  refuse,
  requestTo,
  seats,
  settle,
  SHOW,
  text,
  wait,
} from './testing';

const name = (place: number) =>
  screen.getByLabelText<HTMLInputElement>(`Name of the person in place ${place}`);
const card = (result: string) => screen.getByRole<HTMLInputElement>('radio', { name: result });
const timeLeft = () =>
  [...document.querySelectorAll('[role=timer]')].map((clock) => clock.textContent);
const warning = () => document.querySelector('.only-heard')?.textContent;
const payment = () => requestTo('POST', ORDERS);
const title = () => TestBed.inject(Title).getTitle();

async function write(place: number, value: string): Promise<void> {
  fireEvent.input(name(place), { target: { value } });
  fireEvent.blur(name(place));
  await settle();
}

async function openHold(changes: Partial<HoldDetails> = {}): Promise<void> {
  await openStep(HoldPage, { holdId: 'hold-1' });
  await answer(HOLD, aHold(changes));
  if ((changes.status ?? 'ACTIVE') === 'ACTIVE') {
    await answer(SHOW, aShow());
  }
}

async function openAndPay(): Promise<void> {
  await openHold();
  await write(1, 'Lucía Ferrer');
  await write(2, ' Bruno   Ferrer ');
  await press('Pay €76.00');
}

const answerOrders = (...items: OrderDetails[]) => answer(ORDERS, { items });

async function answerDialog(value: string): Promise<void> {
  const dialog = document.querySelector('dialog')!;
  dialog.returnValue = value;
  dialog.open = false;
  fireEvent(dialog, new Event('close'));
  await settle();
}

async function giveUp(): Promise<void> {
  await press('Give up these two places');
  await answerDialog('give-up');
}

async function returnToTab(): Promise<void> {
  document.dispatchEvent(new Event('visibilitychange'));
  await settle();
}

describe('HoldPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: new Date('2026-12-24T20:44:18') });
    logIn.mockClear();
    // jsdom does not implement the modal
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
  });

  afterEach(() => {
    Reflect.deleteProperty(HTMLDialogElement.prototype, 'showModal');
    try {
      http().verify();
    } finally {
      vi.useRealTimers();
    }
  });

  it('says which places are held, until when and for how much', async () => {
    await openHold();

    expect(heading()).toBe('These two places are yours until 20:52');
    expect(text()).toContain('Los Faroles. Saturday 30 January, 21:00');
    expect(text()).toContain('2 places. Standing, no assigned place');
    expect(text()).toContain('2 places at €38.00');
    expect(title()).toBe('Pay for your places | Butaca');
    expect(document.activeElement?.tagName).toBe('H1');
  });

  it('speaks of one place in singular', async () => {
    await openHold({ quantity: 1 });

    expect(heading()).toBe('This place is yours until 20:52');
    await press('Give up this place');
    expect(screen.getByRole('dialog', { name: 'Give up this place in Floor?' })).toBeTruthy();
    expect(button('Give it up')).toBeTruthy();
  });

  it('lets the buyer pay when the show did not load', async () => {
    await openStep(HoldPage, { holdId: 'hold-1' });
    await answer(HOLD, aHold());
    await refuse(requestTo('GET', SHOW), 500);
    expect(button('Pay €76.00')).toBeTruthy();

    await press('Try again');
    await answer(SHOW, aShow());

    expect(text()).toContain('Palacio del Puerto');
  });

  describe('the clock', () => {
    it.each(['2026-12-24T20:44:18', '2026-12-24T21:44:18'])(
      'counts with the time of the server when the device says %s',
      async (now) => {
        vi.setSystemTime(new Date(now));
        await openHold();
        expect(timeLeft()).toEqual(['07:42', '07:42']);

        await wait(60_000);

        expect(timeLeft()).toEqual(['06:42', '06:42']);
      },
    );

    it('is heard only at 5, 2 and 1 minutes', async () => {
      await openHold();
      const heard: (string | null | undefined)[] = [warning()];
      for (let second = 0; second < 455; second++) {
        await wait(1_000);
        if (warning() !== heard.at(-1)) {
          heard.push(warning());
        }
      }

      expect(heard).toEqual([
        '',
        '5 minutes left to pay',
        '2 minutes left to pay',
        '1 minute left to pay',
      ]);
    });

    it('asks the server at zero, and only the server says that the time ran out', async () => {
      await openHold();
      await write(1, 'Lucía Ferrer');
      await wait(462_000);
      expect(timeLeft()).toEqual(['00:00', '00:00']);
      expect(heading()).toContain('yours until');

      // The server still sees it active, so the page asks again after a pause
      await answer(HOLD, aHold({ serverTime: '2026-12-24T20:52:00' }));
      expect(name(1).value).toBe('Lucía Ferrer');
      http().expectNone(HOLD);
      await wait(1_250);
      await answer(HOLD, aHold({ status: 'EXPIRED' }));

      expect(heading()).toBe('The time to pay ran out');
      expect(document.activeElement?.textContent).toBe('The time to pay ran out');
      expect(screen.getByRole('link').getAttribute('href')).toBe('/shows/show-1');
      expect(title()).toBe('Time ran out | Butaca');
    });

    it('keeps the names when that check fails, and lets the buyer ask again', async () => {
      await openHold();
      await write(1, 'Lucía Ferrer');
      await wait(462_000);
      await refuse(requestTo('GET', HOLD), 0);
      expect(text()).toContain('We could not check if the time to pay has ended');
      expect(name(1).value).toBe('Lucía Ferrer');

      await press('Try again');
      await answer(HOLD, aHold({ status: 'EXPIRED' }));

      expect(heading()).toBe('The time to pay ran out');
    });

    it('is corrected when the buyer returns to the tab', async () => {
      await openHold();
      await write(1, 'Lucía Ferrer');

      await returnToTab();
      await answer(HOLD, aHold({ serverTime: '2026-12-24T20:51:00' }));

      expect(timeLeft()[0]).toBe('01:00');
      expect(name(1).value).toBe('Lucía Ferrer');
    });

    it('never says that 0 minutes are left, after the computer slept', async () => {
      await openHold();
      const now = vi.spyOn(performance, 'now').mockReturnValue(performance.now() + 480_000);

      await wait(300);
      now.mockRestore();

      expect(timeLeft()[0]).toBe('00:00');
      expect(warning()).toBe('');
      requestTo('GET', HOLD);
    });

    it('does nothing when the buyer leaves the tab', async () => {
      await openHold();
      const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');

      await returnToTab();

      http().expectNone(HOLD);
      visibility.mockRestore();
    });
  });

  describe('the names', () => {
    it('are all needed', async () => {
      await openHold();
      await write(1, 'Lucía Ferrer');
      await write(2, '   ');

      await press('Pay €76.00');

      expect(text()).toContain('Enter a name.');
      expect(document.activeElement).toBe(name(2));
    });

    it('cannot be repeated, whatever their capitals and spaces are', async () => {
      await openHold();
      await write(1, 'Lucía Ferrer');
      await write(2, ' LUCÍA  ferrer');
      expect(text()).toContain('Lucía Ferrer already has place 1. Enter someone else.');
      expect(name(1).hasAttribute('aria-invalid')).toBe(false);
      expect(name(2).getAttribute('aria-invalid')).toBe('true');

      await press('Pay €76.00');
      expect(document.activeElement).toBe(name(2));

      await write(2, 'Bruno Ferrer');
      expect(text()).not.toContain('already has');
    });

    it('do not count as repeated while they are empty', async () => {
      await openHold();
      await press('Pay €76.00');

      expect(text()).not.toContain('already has');
      expect(screen.getAllByText('Enter a name.')).toHaveLength(2);
    });

    it('have 200 characters at most', async () => {
      await openHold();
      await write(1, 'x'.repeat(201));

      expect(text()).toContain('Use 200 characters or fewer.');
    });
  });

  describe('paying', () => {
    it.each([
      ['Approved', 'tok_ok'],
      ['Declined by the bank', 'tok_authorize_decline'],
      ['The bank answers late', 'tok_authorize_late'],
      ['Approved, but the charge fails', 'tok_capture_decline'],
    ])('with "%s" sends %s, and follows the order', async (result, token) => {
      await openHold();
      await write(1, 'Lucía Ferrer');
      await write(2, ' Bruno   Ferrer ');
      card(result).click();
      await press('Pay €76.00');

      const request = payment();
      expect(request.request.body).toEqual({
        holdId: 'hold-1',
        attendees: [{ name: 'Lucía Ferrer' }, { name: 'Bruno Ferrer' }],
        paymentToken: token,
      });
      expect(request.request.headers.get('Idempotency-Key')).toBe('hold-1');
      request.flush(anOrder());
      await settle();
      expect(address()).toBe('/orders/order-1');
    });

    it('sends one request with two clicks', async () => {
      await openHold();
      await write(1, 'Lucía Ferrer');
      await write(2, 'Bruno Ferrer');

      button('Pay €76.00').click();
      button('Pay €76.00').click();
      await settle();
      await press('Paying €76.00');

      payment().flush(anOrder());
    });

    it('tries the same payment again by itself when no answer arrives', async () => {
      await openAndPay();
      const sent = [payment()];
      for (const [status, pause] of [
        [0, 1_000],
        [502, 2_000],
        [504, 4_000],
      ]) {
        await refuse(sent.at(-1)!, status);
        await wait(pause - 100);
        http().expectNone(ORDERS);
        await wait(100);
        sent.push(payment());
      }
      expect(name(1).readOnly).toBe(true);
      expect(card('Approved').disabled).toBe(true);
      sent.at(-1)!.flush(anOrder());
      await settle();

      expect(address()).toBe('/orders/order-1');
      const contents = sent.map(({ request }) => [
        request.headers.get('Idempotency-Key'),
        JSON.stringify(request.body),
      ]);
      expect(new Set(contents.map(String)).size).toBe(1);
    });

    it('says that it does not know, and only lets the buyer send the same again', async () => {
      await openAndPay();
      for (const pause of [1_000, 2_000, 4_000, 0]) {
        await refuse(payment(), 503);
        await wait(pause);
      }
      expect(text()).toContain(
        'We do not know if your payment started. Trying again never charges you twice.',
      );
      expect(screen.queryByRole('alert')).toBeNull();
      expect(name(1).readOnly).toBe(true);
      expect(card('Approved').disabled).toBe(true);
      // First, whether the payment started
      expect(screen.queryByRole('button', { name: /Give up/ })).toBeNull();

      await press('Try again');
      const request = payment();
      expect(request.request.headers.get('Idempotency-Key')).toBe('hold-1');
      request.flush(anOrder());
      await settle();
      expect(address()).toBe('/orders/order-1');
    });

    it('waits as long as the server says while the first request is in progress', async () => {
      await openAndPay();
      const type = '/problems/request-in-progress';
      await refuse(payment(), 409, { type, headers: { 'Retry-After': '3' } });
      await wait(2_900);
      http().expectNone(ORDERS);
      await wait(100);

      // Neither for minutes, nor less than its own waits without that header
      await refuse(payment(), 409, { type, headers: { 'Retry-After': '3600' } });
      await wait(10_000);
      await refuse(payment(), 409, { type });
      await wait(4_000);
      await refuse(payment(), 409, { type });

      expect(text()).toContain('We do not know if your payment started');
    });

    it('does not check the hold in the middle of a payment, but does it at the end', async () => {
      await openAndPay();
      const request = payment();
      await returnToTab();
      await wait(462_000);
      http().expectNone(HOLD);

      await refuse(request, 422, { type: '/problems/validation-failed' });

      await answer(HOLD, aHold({ status: 'EXPIRED' }));
      expect(heading()).toBe('The time to pay ran out');
    });

    it('stops when the buyer leaves the page', async () => {
      await openAndPay();
      const request = payment();

      leave();

      expect(request.cancelled).toBe(true);
    });

    it('writes nothing in the console when the purchase takes the place of the form', async () => {
      const written = [vi.spyOn(console, 'warn'), vi.spyOn(console, 'error')];
      await openAndPay();
      vi.spyOn(TestBed.inject(Router), 'navigate').mockImplementation(() => {
        leave();
        return Promise.resolve(true);
      });

      payment().flush(anOrder());
      await settle();

      written.forEach((write) => expect(write).not.toHaveBeenCalled());
      vi.restoreAllMocks();
    });

    it('lets the buyer pay again when the purchase does not open', async () => {
      await openAndPay();
      vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(false);

      payment().flush(anOrder());
      await settle();

      expect(button('Pay €76.00').hasAttribute('aria-disabled')).toBe(false);
      vi.restoreAllMocks();
    });

    it('explains that the time ran out', async () => {
      await openAndPay();
      await refuse(payment(), 409, { type: '/problems/hold-expired' });

      expect(heading()).toBe('The time to pay ran out');
    });

    it('explains that another payment started, when the content is different', async () => {
      await openAndPay();
      await refuse(payment(), 422, { type: '/problems/idempotency-key-reused' });
      await answerOrders(anOrder());

      expect(heading()).toBe('You already started to pay for these places');
    });

    it('asks for the hold when it is not active, and says what its status is', async () => {
      await openAndPay();
      await refuse(payment(), 409, { type: '/problems/hold-not-active' });
      expect(screen.getByRole('alert').textContent).toContain('the payment did not start');

      await answer(HOLD, aHold({ status: 'RELEASED' }));
      await answerOrders();

      expect(heading()).toBe('These places are no longer yours');
    });

    it('lets the buyer correct what the server did not accept', async () => {
      await openAndPay();
      await refuse(payment(), 422, { type: '/problems/validation-failed' });

      expect(screen.getByRole('alert').textContent).toContain('were not accepted');
      expect(name(1).readOnly).toBe(false);
    });

    it('says that the hold was not found', async () => {
      await openAndPay();
      await refuse(payment(), 404);
      await refuse(requestTo('GET', HOLD), 404);

      expect(heading()).toBe('We could not find these places');
    });

    it('offers to log in again when the session ended', async () => {
      await openAndPay();
      await refuse(payment(), 401);

      await press('Log in');

      expect(logIn).toHaveBeenCalledWith(address());
    });
  });

  describe('giving the places up', () => {
    it('asks first, and does nothing if the buyer keeps them', async () => {
      await openHold();
      await press('Give up these two places');
      expect(
        screen.getByRole('dialog', {
          name: 'Give up these two places in Floor?',
          description: 'They go back on sale at once, and someone else can take them.',
        }),
      ).toBeTruthy();

      await answerDialog('keep');

      expect(heading()).toContain('yours until');
    });

    it('returns to the show', async () => {
      await openHold();
      await giveUp();
      expect(button('Giving up these two places').getAttribute('aria-disabled')).toBe('true');

      requestTo('DELETE', HOLD).flush(null, { status: 204, statusText: 'No Content' });
      await settle();

      expect(address()).toBe('/shows/show-1');
    });

    it('shows the purchase when they are already being paid', async () => {
      await openHold();
      await giveUp();
      await refuse(requestTo('DELETE', HOLD), 409, { type: '/problems/hold-not-active' });

      await answer(HOLD, aHold({ status: 'LOCKED' }));
      await answerOrders(anOrder());

      expect(heading()).toBe('You already started to pay for these places');
    });

    it('waits for the answer before checking the hold', async () => {
      await openHold();
      await giveUp();
      await returnToTab();
      http().expectNone({ method: 'GET', url: HOLD });

      requestTo('DELETE', HOLD).flush(null, { status: 204, statusText: 'No Content' });
      await settle();

      expect(address()).toBe('/shows/show-1');
    });

    it('stops when the buyer leaves the page', async () => {
      // Vitest fails the run if the page still reacts to the answer
      await openHold();
      await giveUp();
      const request = requestTo('DELETE', HOLD);

      leave();
      await settle();

      expect(request.cancelled).toBe(true);
    });

    it('does not say that it failed when no answer arrives', async () => {
      await openHold();
      await giveUp();
      await refuse(requestTo('DELETE', HOLD), 0);

      expect(text()).toContain('we do not know if you gave up these two places');
      expect(screen.queryByRole('alert')).toBeNull();
      expect(button('Give up these two places').hasAttribute('aria-disabled')).toBe(false);
    });

    it('offers to log in again when the session ended', async () => {
      await openHold();
      await giveUp();
      await refuse(requestTo('DELETE', HOLD), 401);

      expect(screen.getByRole('alert').textContent).toContain('Your session ended');
    });
  });

  describe('numbered seats', () => {
    const inSeat = (place: string) =>
      screen.getByLabelText<HTMLInputElement>(`Name of the person in ${place}`);
    const writeIn = async (place: string, value: string) => {
      fireEvent.input(inSeat(place), { target: { value } });
      fireEvent.blur(inSeat(place));
      await settle();
    };
    const openSeats = (...held: HoldDetails['seats']) =>
      openHold({
        sectionId: 'circle',
        quantity: held.length,
        seats: held,
        unitPrice: { currency: 'EUR', minorUnits: 6400 },
      });

    it('shows the row, the seat and the section of each one', async () => {
      await openSeats(...seats('E', 12, 13));

      expect(heading()).toBe('These two seats are yours until 20:52');
      expect(text()).toContain('2 seats at €64.00');
      const terms = screen
        .getAllByRole('term')
        .map((term) => `${term.textContent} ${term.nextElementSibling?.textContent}`);
      expect(terms).toEqual([
        ...['Row E', 'Seat 12', 'Section Circle'],
        ...['Row E', 'Seat 13', 'Section Circle'],
      ]);
    });

    it('sends each name in the place of its seat', async () => {
      const held = [...seats('F', 12), ...seats('E', 13, 12)];
      await openSeats(...held);

      await writeIn('row E, seat 12', 'Lucía Ferrer');
      await writeIn('row F, seat 12', 'Bruno Ferrer');
      await writeIn('row E, seat 13', 'Ada Ferrer');
      await press(/^Pay/);

      const request = payment();
      expect(request.request.body).toMatchObject({
        attendees: [{ name: 'Bruno Ferrer' }, { name: 'Ada Ferrer' }, { name: 'Lucía Ferrer' }],
      });
      request.flush(anOrder());
    });

    it('says the row and the seat in every mistake', async () => {
      await openSeats(...seats('E', 12), ...seats('F', 12));
      await writeIn('row E, seat 12', 'Lucía Ferrer');
      await writeIn('row F, seat 12', 'lucía ferrer');
      expect(text()).toContain('Lucía Ferrer already has row E, seat 12. Enter someone else.');

      await writeIn('row F, seat 12', '');

      expect(text()).toContain('Enter the name of the person in row F, seat 12.');
    });

    it('keeps the names when the hold is checked', async () => {
      await openSeats(...seats('E', 12));
      await writeIn('row E, seat 12', 'Lucía Ferrer');

      await returnToTab();
      await answer(HOLD, aHold({ sectionId: 'circle', quantity: 1, seats: seats('E', 12) }));

      expect(inSeat('row E, seat 12').value).toBe('Lucía Ferrer');
    });

    it.each([
      [[...seats('E', 12)], 'this seat', 'Give up row E, seat 12?', 'Keep my seat'],
      [
        [...seats('E', 12, 13)],
        'these two seats',
        'Give up row E, seats 12 and 13?',
        'Keep my seats',
      ],
      [
        [...seats('E', 1, 2, 3), ...seats('F', 9)],
        'these four seats',
        'Give up row E, seats 1, 2 and 3, and row F, seat 9?',
        'Keep my seats',
      ],
      [
        [...seats('E', 1, 2, 3, 4, 5, 6)],
        'these 6 seats',
        'Give up these 6 seats?',
        'Keep my seats',
      ],
    ])('names them before giving them up (%#)', async (held, these, question, keep) => {
      await openSeats(...held);

      await press(`Give up ${these}`);

      expect(screen.getByRole('dialog', { name: question })).toBeTruthy();
      expect(button(keep)).toBeTruthy();
    });
  });

  describe('a hold that was already paid', () => {
    it.each(['LOCKED', 'SOLD'] as const)(
      'shows every purchase for the show when it is %s',
      async (status) => {
        await openHold({ status });
        await answerOrders(
          anOrder({ status: 'COMPLETED' }),
          anOrder({ orderId: 'order-2', quantity: 1 }),
          anOrder({ orderId: 'order-3', showId: 'another' }),
        );

        expect(heading()).toBe('You already started to pay for these places');
        const links = screen.getAllByRole('link');
        expect(links.map((link) => link.getAttribute('href'))).toEqual([
          '/orders/order-1',
          '/orders/order-2',
        ]);
        expect(links[1].textContent).toMatch(/1 place in Floor,\s+€76.00/);
        expect(text()).toContain('24 December, 20:45. Your purchase is complete');
      },
    );

    it('looks again when the purchase is not in the list', async () => {
      await openHold({ status: 'LOCKED' });
      await answerOrders();
      expect(text()).toContain('The purchase is not in your list yet');

      await press('Look again');
      await answerOrders(anOrder());

      expect(screen.getAllByRole('link')).toHaveLength(1);
    });

    it('loads the purchases again after a failure', async () => {
      await openHold({ status: 'SOLD' });
      await refuse(requestTo('GET', ORDERS), 500);

      await press('Try again');
      await answerOrders(anOrder());

      expect(screen.getAllByRole('link')).toHaveLength(1);
    });
  });

  describe('a hold that was released', () => {
    it('leads to the show when the buyer gave it up', async () => {
      await openHold({ status: 'RELEASED' });
      await answerOrders(anOrder({ showId: 'another' }));

      expect(heading()).toBe('These places are no longer yours');
      expect(screen.getAllByRole('link').map((link) => link.getAttribute('href'))).toEqual([
        '/shows/show-1',
      ]);
      expect(text()).not.toContain('not in your list');
    });

    it('shows the purchase that was cancelled, when there is one', async () => {
      await openHold({ status: 'RELEASED' });
      await answerOrders(anOrder({ status: 'CANCELLED', failureReason: 'PAYMENT_DECLINED' }));

      expect(screen.getByRole('link', { name: /2 places in Floor/ })).toBeTruthy();
      expect(text()).toContain('This purchase was cancelled');
    });
  });

  it('starts again with another hold', async () => {
    await openAndPay();
    await refuse(payment(), 409, { type: '/problems/hold-expired' });
    expect(heading()).toBe('The time to pay ran out');

    await goTo({ holdId: 'hold-2' });
    expect(heading()).toBe('Loading your places');
    await answer('/api/v1/holds/hold-2', aHold({ holdId: 'hold-2' }));
    await answer(SHOW, aShow());

    expect(heading()).toContain('yours until');
    expect(name(1).value).toBe('');
  });

  it('says that a hold of another buyer was not found', async () => {
    await openStep(HoldPage, { holdId: 'hold-1' });
    expect(heading()).toBe('Loading your places');
    await refuse(requestTo('GET', HOLD), 404);

    expect(heading()).toBe('We could not find these places');
    expect(title()).toBe('Not found | Butaca');
  });

  it('offers to log in again, and to return here', async () => {
    await openStep(HoldPage, { holdId: 'hold-1' });
    await refuse(requestTo('GET', HOLD), 401);
    expect(heading()).toBe('Your session ended');

    await press('Log in');

    expect(logIn).toHaveBeenCalledWith(address());
  });

  it('loads again after a failure', async () => {
    await openStep(HoldPage, { holdId: 'hold-1' });
    await refuse(requestTo('GET', HOLD), 0);
    expect(heading()).toBe('Your places did not load');

    await press('Try again');
    await answer(HOLD, aHold());
    await answer(SHOW, aShow());

    expect(heading()).toContain('yours until');
  });
});
