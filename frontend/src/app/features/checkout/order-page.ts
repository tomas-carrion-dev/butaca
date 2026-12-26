import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Button } from '../../shared/button/button';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { PricePipe } from '../../shared/price/price-pipe';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { ZonePipe } from '../../shared/zone/zone-pipe';
import { longerThanUsual, orderProgress } from './order-progress';
import { orderWords } from '../../core/api/order-words';
import { pageTitle } from '../../shared/page-title/page-title';
import { countPlaces } from './places';
import { StepFailure } from './step-failure';
import { StepFocus } from '../../shared/step-focus/step-focus';

@Component({
  selector: 'butaca-order-page',
  imports: [
    Button,
    DatePipe,
    LoadingTickets,
    PricePipe,
    RouterLink,
    StepFailure,
    StepFocus,
    TicketCard,
    ZonePipe,
  ],
  styleUrls: ['./step.css', './order-page.css'],
  template: `
    @if (failure(); as failure) {
      <butaca-step-failure subject="order" [failure]="failure" />
    } @else {
      <!-- Always the same elements, so each change is announced -->
      <div class="news" aria-live="polite">
        <h1 butacaStepFocus>{{ words()?.heading ?? 'Loading your purchase' }}</h1>
        @if (words()?.detail; as detail) {
          <p>{{ detail }}</p>
        }
        @if (confirming() && slow()) {
          <p>
            It is taking longer than usual. The places are still held for you, and you do not need
            to pay again.
          </p>
        }
        @if (interrupted()) {
          <p>
            We cannot check your purchase right now. It can be your connection or our server. We
            keep trying.
          </p>
        }
      </div>
      @if (order(); as order) {
        <butaca-ticket-card [state]="order.status === 'COMPLETED' ? 'mine' : 'available'">
          <h2>{{ order.showTitle }}</h2>
          <p>
            <time [attr.datetime]="order.showStartsAt"
              >{{ order.showStartsAt | date: 'EEEE d MMMM y, HH:mm' }}
              {{ order.showStartsAt | butacaZone }}</time
            >
          </p>
          <p class="figure">{{ places() }} in {{ order.sectionName }}</p>
          <div stub>
            <p>{{ words()?.money }}</p>
            <p class="figure">{{ order.totalPrice | butacaPrice }}</p>
          </div>
        </butaca-ticket-card>
        @if (order.status === 'COMPLETED') {
          <a butacaButton routerLink="/tickets">See your tickets</a>
        }
        @if (order.status === 'CANCELLED') {
          <a butacaButton [routerLink]="['/shows', order.showId]">Back to the show</a>
        }
      } @else {
        <butaca-loading-tickets />
      }
    }
  `,
})
export class OrderPage {
  /** From the address. */
  readonly orderId = input.required<string>();

  private readonly progress = orderProgress(this.orderId);
  protected readonly slow = longerThanUsual(this.orderId);

  protected readonly order = computed(() => this.progress().order);
  protected readonly words = computed(() => {
    const order = this.order();
    return order && orderWords(order);
  });
  protected readonly places = computed(() => countPlaces(this.order()?.quantity ?? 0));
  protected readonly confirming = computed(() =>
    ['AUTHORIZING', 'CAPTURING'].includes(this.order()?.status ?? ''),
  );

  protected readonly interrupted = computed(() => this.progress().failure === 'unknown');
  protected readonly failure = computed(() => {
    const { failure } = this.progress();
    return failure === 'unknown' ? undefined : failure;
  });

  constructor() {
    pageTitle(() =>
      this.failure() === 'not-found' ? 'Not found' : (this.words()?.heading ?? 'Your purchase'),
    );
  }
}
