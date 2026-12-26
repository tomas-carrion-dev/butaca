import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { screen } from '@testing-library/angular';
import type { OrderDetails } from '../../core/api/butaca-v1';
import { OrderPage } from './order-page';
import {
  anOrder,
  answer,
  goTo,
  heading,
  http,
  leave,
  logIn,
  openStep,
  ORDER,
  press,
  refuse,
  requestTo,
  text,
  wait,
} from './testing';

async function openOrder(changes: Partial<OrderDetails> = {}): Promise<void> {
  await openStep(OrderPage, { orderId: 'order-1' });
  await answer(ORDER, anOrder(changes));
}

const ticket = () => document.querySelector('butaca-ticket-card')?.getAttribute('data-state');
const looksWrong = () => document.querySelector('[role=alert], [data-kind=error], svg');

describe('OrderPage', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: new Date('2026-12-24T20:45:00') });
    logIn.mockClear();
  });

  afterEach(() => {
    try {
      http().verify();
    } finally {
      vi.useRealTimers();
    }
  });

  it.each([
    ['AUTHORIZING', 'We are confirming your payment', 'Total'],
    ['CAPTURING', 'We are confirming your payment', 'Total'],
    ['ISSUING', 'Paid. We are preparing your tickets', 'Paid'],
    ['VOIDING', 'This purchase is not going ahead', 'You will not be charged'],
    ['REFUNDING', 'Your money is on its way back', 'Being returned'],
  ] as const)(
    'goes on asking while it is %s, and never as an error',
    async (status, title, money) => {
      await openOrder({ status });

      expect(heading()).toBe(title);
      expect(text()).toContain(money);
      expect(looksWrong()).toBeNull();
      expect(ticket()).toBe('available');
      expect(TestBed.inject(Title).getTitle()).toBe(`${title} | Butaca`);
      expect(screen.queryByRole('link')).toBeNull();
      await wait(1_000);
      requestTo('GET', ORDER);
    },
  );

  it.each([
    ['COMPLETED', 'Your purchase is complete', 'mine'],
    ['CANCELLED', 'This purchase was cancelled', 'available'],
    ['REFUNDED', 'Your money was returned', 'available'],
  ] as const)('stops asking when it is %s', async (status, title, state) => {
    await openOrder({ status });

    expect(heading()).toBe(title);
    expect(ticket()).toBe(state);
    await wait(60_000);
    http().expectNone(ORDER);
  });

  it('says what was bought', async () => {
    await openOrder({ status: 'COMPLETED' });

    expect(screen.getByRole('heading', { level: 2 }).textContent).toBe('Los Faroles');
    expect(text()).toMatch(/Saturday 30 January 2027, 21:00 GMT/);
    expect(text()).toContain('2 places in Floor');
    expect(text()).toMatch(/Paid\s*€76.00/);
    const tickets = screen.getByRole('link', { name: 'See your tickets' });
    expect(tickets.getAttribute('href')).toBe('/tickets');
  });

  it.each([
    ['PAYMENT_DECLINED', 'The bank declined the card.'],
    ['PAYMENT_UNAVAILABLE', 'We could not reach the payment service.'],
    ['CAPTURE_FAILED', 'the charge did not go through.'],
    ['DEADLINE_PASSED', 'The bank took too long to confirm the payment'],
  ] as const)('explains %s, and that nothing was charged', async (failureReason, reason) => {
    await openOrder({ status: 'CANCELLED', failureReason });

    expect(text()).toContain(reason);
    expect(text()).toContain('You were not charged');
    const link = screen.getByRole('link', { name: 'Back to the show' });
    expect(link.getAttribute('href')).toBe('/shows/show-1');
  });

  it.each(['REFUNDING', 'REFUNDED'] as const)('explains why it is %s', async (status) => {
    await openOrder({ status, failureReason: 'TICKETS_NOT_ISSUED' });

    expect(text()).toContain('We could not issue your tickets.');
    if (status === 'REFUNDING') {
      await wait(1_000);
      requestTo('GET', ORDER);
    }
  });

  it('asks every second, and every 3 from the 10 seconds, after each answer', async () => {
    await openOrder();
    for (let question = 0; question < 9; question++) {
      await wait(950);
      await answer(ORDER, anOrder());
    }
    expect(text()).not.toContain('longer than usual');

    await wait(950);
    const late = requestTo('GET', ORDER);
    // The next question waits for this answer
    await wait(5_000);
    http().expectNone(ORDER);
    expect(text()).toContain('It is taking longer than usual. The places are still held for you');
    expect(text()).toContain('you do not need to pay again');
    expect(looksWrong()).toBeNull();
    late.flush(anOrder());

    await wait(2_900);
    http().expectNone(ORDER);
    await wait(100);
    await answer(ORDER, anOrder({ status: 'COMPLETED' }));
    expect(heading()).toBe('Your purchase is complete');
    expect(text()).not.toContain('longer than usual');
  });

  it('keeps the last status when a question fails, and goes on', async () => {
    await openOrder({ status: 'CAPTURING' });
    await wait(1_000);
    await refuse(requestTo('GET', ORDER), 0);

    expect(heading()).toBe('We are confirming your payment');
    expect(text()).toContain('We keep trying');
    expect(looksWrong()).toBeNull();

    await wait(1_000);
    await answer(ORDER, anOrder({ status: 'COMPLETED' }));
    expect(text()).not.toContain('We keep trying');
  });

  it('goes on when even the first question fails', async () => {
    await openStep(OrderPage, { orderId: 'order-1' });
    expect(heading()).toBe('Loading your purchase');
    await refuse(requestTo('GET', ORDER), 503);
    expect(text()).toContain('We keep trying');

    await wait(1_000);
    await answer(ORDER, anOrder({ status: 'COMPLETED' }));

    expect(heading()).toBe('Your purchase is complete');
  });

  it('stops when the buyer leaves', async () => {
    await openOrder();
    await wait(1_000);
    const question = requestTo('GET', ORDER);

    leave();

    expect(question.cancelled).toBe(true);
  });

  it('starts again with another order', async () => {
    await openOrder({ status: 'COMPLETED' });
    await wait(10_000);
    await goTo({ orderId: 'order-2' });
    expect(heading()).toBe('Loading your purchase');

    await answer('/api/v1/orders/order-2', anOrder({ orderId: 'order-2' }));

    expect(heading()).toBe('We are confirming your payment');
    expect(text()).not.toContain('longer than usual');
    await wait(1_000);
    requestTo('GET', '/api/v1/orders/order-2');
  });

  it.each([
    ['of another buyer', 404],
    ['whose id is not valid', 400],
  ])('says that an order %s was not found', async (_, status) => {
    await openStep(OrderPage, { orderId: 'order-1' });
    await refuse(requestTo('GET', ORDER), status);

    expect(heading()).toBe('We could not find this purchase');
    expect(text()).toContain('belongs to another account');
    expect(TestBed.inject(Title).getTitle()).toBe('Not found | Butaca');
    await wait(60_000);
  });

  it('offers to log in again when the session ends while it waits', async () => {
    await openOrder();
    await wait(1_000);
    await refuse(requestTo('GET', ORDER), 401);
    expect(heading()).toBe('Your session ended');

    await press('Log in');

    expect(logIn).toHaveBeenCalled();
  });
});
