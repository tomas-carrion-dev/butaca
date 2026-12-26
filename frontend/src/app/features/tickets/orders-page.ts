import { DatePipe } from '@angular/common';
import { Component, computed } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { OrderDetails } from '../../core/api/butaca-v1';
import { orderWords } from '../../core/api/order-words';
import { pagedList } from '../../core/api/paged-list';
import { PricePipe } from '../../shared/price/price-pipe';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { count } from './count';
import { ListProgress } from './list-progress';

@Component({
  selector: 'butaca-orders-page',
  imports: [DatePipe, ListProgress, PricePipe, RouterLink, TicketCard],
  styleUrls: ['./list-page.css', './orders-page.css'],
  template: `
    <h1>Your purchases</h1>

    <div role="status">
      @if (empty()) {
        <h2>You have not bought anything yet</h2>
        <p><a routerLink="/">See all the shows</a></p>
      } @else {
        <p>{{ summary() }}</p>
      }
    </div>

    @if (orders().length > 0) {
      <ul>
        @for (order of orders(); track order.orderId) {
          <li>
            <butaca-ticket-card [state]="order.status === 'COMPLETED' ? 'mine' : 'available'">
              <h2>
                <a [routerLink]="['/orders', order.orderId]">{{ order.showTitle }}</a>
              </h2>
              <p class="progress">{{ order.words.heading }}</p>
              <p>
                {{ order.tickets }},
                <time [attr.datetime]="order.createdAt">{{
                  order.createdAt | date: 'd MMMM y, HH:mm'
                }}</time>
              </p>
              <div stub>
                <p>{{ order.words.money }}</p>
                <p class="total">{{ order.totalPrice | butacaPrice }}</p>
              </div>
            </butaca-ticket-card>
          </li>
        }
      </ul>
    }
    <butaca-list-progress [list]="list" items="purchases" />
  `,
})
export class OrdersPage {
  protected readonly list = pagedList<OrderDetails>('/api/v1/orders');
  protected readonly orders = computed(() =>
    this.list.shown().items.map((order) => ({
      ...order,
      tickets: count(order.quantity, 'ticket'),
      words: orderWords(order),
    })),
  );
  protected readonly empty = computed(
    () => this.orders().length === 0 && !this.list.loading() && !this.list.failed(),
  );
  protected readonly summary = computed(() => {
    const { items, nextCursor } = this.list.shown();
    if (items.length === 0) {
      return this.list.loading() ? 'Loading your purchases' : '';
    }
    const purchases = count(items.length, 'purchase');
    return nextCursor ? `First ${purchases}` : purchases;
  });
}
