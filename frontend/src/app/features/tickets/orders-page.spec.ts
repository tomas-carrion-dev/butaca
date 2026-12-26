import { screen } from '@testing-library/angular';
import { OrdersPage } from './orders-page';
import { anOrder, answer, logIn, openPage, ORDERS, press, refuse, text } from './testing';

const state = () => document.querySelector('li butaca-ticket-card')?.getAttribute('data-state');

describe('OrdersPage', () => {
  it('says what was bought, when, for how much and how it goes', async () => {
    await openPage(OrdersPage);
    expect(text()).toContain('Loading your purchases');
    await answer(ORDERS, { items: [anOrder()] });

    const show = await screen.findByRole('link', { name: 'Los Faroles' });
    expect(show.getAttribute('href')).toBe('/orders/order-1');
    expect(text()).toContain('1 purchase');
    expect(text()).toContain('Your purchase is complete');
    expect(text()).toContain('2 tickets, 24 December 2026, 20:45');
    expect(text()).toMatch(/Paid\s*€76.00/);
    expect(state()).toBe('mine');
  });

  it('does not show as owned what was cancelled', async () => {
    await openPage(OrdersPage);
    await answer(ORDERS, { items: [anOrder({ status: 'CANCELLED', quantity: 1 })] });

    await screen.findByText('This purchase was cancelled');
    expect(text()).toContain('1 ticket,');
    expect(text()).toContain('Not charged');
    expect(state()).toBe('available');
  });

  it('brings more, and tries again if they fail', async () => {
    await openPage(OrdersPage);
    await answer(ORDERS, { items: [anOrder()], nextCursor: 'page-2' });
    await screen.findByText('First 1 purchase');
    await press('Show more purchases');
    await refuse(`${ORDERS}?cursor=page-2`, 503);
    await screen.findByRole('alert');

    await press('Try again');
    await answer(`${ORDERS}?cursor=page-2`, { items: [anOrder({ orderId: 'order-2' })] });

    await screen.findByText('2 purchases');
  });

  it('leads to the shows when there are no purchases', async () => {
    await openPage(OrdersPage);
    await answer(ORDERS, { items: [] });

    await screen.findByText('You have not bought anything yet');
    expect(screen.getByRole('link', { name: 'See all the shows' })).toBeTruthy();
  });

  it('tries again when the list does not load', async () => {
    await openPage(OrdersPage);
    await refuse(ORDERS, 0);
    expect((await screen.findByRole('alert')).textContent).toContain('load your purchases');

    await press('Try again');
    await answer(ORDERS, { items: [anOrder()] });

    await screen.findByText('1 purchase');
  });

  it('offers to log in again when the session ended', async () => {
    await openPage(OrdersPage);
    await refuse(ORDERS, 401);
    await screen.findByRole('heading', { name: 'Your session ended' });

    await press('Log in');

    expect(logIn).toHaveBeenCalled();
  });
});
