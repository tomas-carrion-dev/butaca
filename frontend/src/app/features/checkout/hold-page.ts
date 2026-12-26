import { Component, computed, input, linkedSignal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Button } from '../../shared/button/button';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { failureOf } from '../../core/api/failures';
import { pageTitle } from '../../shared/page-title/page-title';
import { PayForm } from './pay-form';
import { ReceivedHold, receivedHold } from './purchases';
import { ShowOrders } from './show-orders';
import { StepFailure } from './step-failure';
import { StepFocus } from '../../shared/step-focus/step-focus';

type Step = 'loading' | 'failure' | 'paying' | 'started' | 'expired' | 'released';

const STEPS: Record<ReceivedHold['hold']['status'], Step> = {
  ACTIVE: 'paying',
  LOCKED: 'started',
  SOLD: 'started',
  EXPIRED: 'expired',
  RELEASED: 'released',
};

const TITLES: Record<Step, string> = {
  loading: 'Your places',
  failure: 'Your places',
  paying: 'Pay for your places',
  started: 'Payment already started',
  expired: 'Time ran out',
  released: 'Places no longer yours',
};

@Component({
  selector: 'butaca-hold-page',
  imports: [Button, LoadingTickets, PayForm, RouterLink, ShowOrders, StepFailure, StepFocus],
  styleUrls: ['./step.css', './hold-page.css'],
  template: `
    @switch (step()) {
      @case ('loading') {
        <div role="status"><h1 butacaStepFocus>Loading your places</h1></div>
        <butaca-loading-tickets />
      }
      @case ('failure') {
        <butaca-step-failure
          subject="hold"
          [failure]="failure() ?? 'unknown'"
          [retrying]="resource.isLoading()"
          (retry)="resource.reload()"
        />
      }
      @case ('started') {
        <h1 butacaStepFocus>You already started to pay for these places</h1>
        <butaca-show-orders [showId]="showId()" [expected]="true" />
      }
      @case ('expired') {
        <h1 butacaStepFocus>The time to pay ran out</h1>
        <p>The places went back on sale, and nothing was charged. You can choose again.</p>
        <a butacaButton [routerLink]="['/shows', showId()]">Back to the show</a>
      }
      @case ('released') {
        <h1 butacaStepFocus>These places are no longer yours</h1>
        <p>They were given up, or their purchase was cancelled. They are back on sale.</p>
        <a butacaButton [routerLink]="['/shows', showId()]">Back to the show</a>
        <butaca-show-orders [showId]="showId()" />
      }
      @case ('paying') {
        @if (known(); as received) {
          <butaca-pay-form
            [received]="received"
            [checking]="resource.isLoading()"
            [checkFailed]="failure() !== undefined"
            [(paying)]="paying"
            (check)="resource.reload()"
            (refused)="refusedAs.set($event)"
          />
        }
      }
    }
  `,
})
export class HoldPage {
  /** From the address. */
  readonly holdId = input.required<string>();

  protected readonly resource = receivedHold(this.holdId);
  protected readonly failure = computed(() => failureOf(this.resource.error()));

  /** The last hold that arrived. A failed check does not close the form with its names. */
  protected readonly known = linkedSignal<
    { holdId: string; received?: ReceivedHold },
    ReceivedHold | undefined
  >({
    source: () => ({
      holdId: this.holdId(),
      received: this.resource.hasValue() ? this.resource.value() : undefined,
    }),
    computation: ({ holdId, received }, previous) =>
      received ?? (previous?.source.holdId === holdId ? previous.value : undefined),
  });
  protected readonly showId = computed(() => this.known()?.hold.showId ?? '');

  protected readonly paying = linkedSignal({ source: this.holdId, computation: () => false });
  protected readonly refusedAs = linkedSignal<string, 'expired' | 'started' | undefined>({
    source: this.holdId,
    computation: () => undefined,
  });

  protected readonly step = computed<Step>(() => {
    const known = this.known();
    const failure = this.failure();
    if (known && this.paying()) {
      return 'paying';
    }
    if (failure && !(known && failure === 'unknown')) {
      return 'failure';
    }
    return known ? (this.refusedAs() ?? STEPS[known.hold.status]) : 'loading';
  });

  constructor() {
    pageTitle(() => (this.failure() === 'not-found' ? 'Not found' : TITLES[this.step()]));
  }
}
