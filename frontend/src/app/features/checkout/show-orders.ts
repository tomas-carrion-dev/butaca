import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Button } from '../../shared/button/button';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { PricePipe } from '../../shared/price/price-pipe';
import { orderWords } from '../../core/api/order-words';
import { countPlaces } from './places';
import { latestOrders } from './purchases';

/**
 * The latest orders of the buyer for one show. The API does not say which hold each one pays, so it
 * shows them all.
 */
@Component({
  selector: 'butaca-show-orders',
  imports: [Button, DatePipe, LoadFailure, PricePipe, RouterLink],
  styleUrl: './show-orders.css',
  template: `
    @if (page.error()) {
      <butaca-load-failure [retrying]="page.isLoading()" (retry)="page.reload()">
        We could not load your purchases for this show.
      </butaca-load-failure>
    } @else if (orders(); as orders) {
      @if (orders.length > 0) {
        <h2>Your purchases for this show</h2>
        <ul>
          @for (order of orders; track order.orderId) {
            <li>
              <a [routerLink]="['/orders', order.orderId]"
                >{{ order.places }} in {{ order.sectionName }},
                {{ order.totalPrice | butacaPrice }}</a
              >
              <p>{{ order.createdAt | date: 'd MMMM, HH:mm' }}. {{ order.heading }}</p>
            </li>
          }
        </ul>
      } @else if (expected()) {
        <p>The purchase is not in your list yet.</p>
        <button
          type="button"
          butacaButton
          variant="quiet"
          [sending]="page.isLoading()"
          (click)="page.reload()"
        >
          {{ page.isLoading() ? 'Looking again' : 'Look again' }}
        </button>
      }
    } @else {
      <p role="status">Looking for your purchases</p>
    }
  `,
})
export class ShowOrders {
  readonly showId = input.required<string>();
  /** There must be one, so its absence is explained. */
  readonly expected = input(false);

  protected readonly page = latestOrders();
  protected readonly orders = computed(() =>
    this.page.hasValue()
      ? this.page
          .value()
          .items.filter(({ showId }) => showId === this.showId())
          .map((order) => ({
            ...order,
            places: countPlaces(order.quantity),
            heading: orderWords(order).heading,
          }))
      : undefined,
  );
}
