import { DatePipe } from '@angular/common';
import {
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  input,
  linkedSignal,
  model,
  output,
  signal,
  untracked,
} from '@angular/core';
import { form, FormField, FormRoot, submit } from '@angular/forms/signals';
import { Router } from '@angular/router';
import type { OrderDetails } from '../../core/api/butaca-v1';
import { showDetails } from '../../core/api/show-queries';
import { Button } from '../../shared/button/button';
import { Dialog } from '../../shared/dialog/dialog';
import { Field, Input } from '../../shared/field/field';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { Message } from '../../shared/message/message';
import { PricePipe } from '../../shared/price/price-pipe';
import { Seat } from '../../shared/seat/seat';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import type { Answer, Problem } from './answers';
import { emptyPayment, paymentRules, samePlaces, TEST_CARDS, tidy } from './attendees';
import { holdClock } from './hold-clock';
import { countPlaces, MOST_IN_WORDS, thesePlaces, Unit } from './places';
import { Purchases, ReceivedHold } from './purchases';
import { capitalized, seatsName } from './seat-map/seat-words';
import { ShowLine } from './show-line';
import { SignedOut } from '../../core/auth/signed-out';
import { StepFocus } from '../../shared/step-focus/step-focus';

type Notice = 'signed-out' | 'not-accepted' | 'changed' | 'release-unknown';

/** Names, test card and payment of an active hold, before its time ends. */
@Component({
  selector: 'butaca-pay-form',
  imports: [
    Button,
    DatePipe,
    Dialog,
    Field,
    FormField,
    FormRoot,
    Input,
    LoadFailure,
    Message,
    PricePipe,
    Seat,
    ShowLine,
    SignedOut,
    StepFocus,
    TicketCard,
  ],
  providers: [Purchases],
  styleUrl: './pay-form.css',
  templateUrl: './pay-form.html',
  host: { '(document:visibilitychange)': 'checkWhenVisible()' },
})
export class PayForm {
  readonly received = input.required<ReceivedHold>();
  readonly checking = input.required<boolean>();
  readonly checkFailed = input.required<boolean>();
  /** While it is true, the page keeps this form: an answer is on its way. */
  readonly paying = model.required<boolean>();
  /** The hold may have changed: ask the server for it again. */
  readonly check = output();
  /** The server refused the payment and said the state of the hold. */
  readonly refused = output<'expired' | 'started'>();

  private readonly purchases = inject(Purchases);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly hold = computed(() => this.received().hold);
  protected readonly clock = holdClock(this.received);

  private readonly showId = computed(() => this.hold().showId);
  protected readonly details = showDetails(this.showId);
  protected readonly show = computed(() =>
    this.details.hasValue() ? this.details.value() : undefined,
  );
  protected readonly section = computed(
    () => this.show()?.sections.find(({ sectionId }) => sectionId === this.hold().sectionId)?.name,
  );

  private readonly quantity = computed(() => this.hold().quantity);
  /** Empty in a section without numbers. */
  protected readonly seats = computed(() => this.hold().seats);
  protected readonly unit = computed<Unit>(() => (this.seats().length > 0 ? 'seat' : 'place'));
  protected readonly count = computed(() => countPlaces(this.quantity(), this.unit()));
  protected readonly these = computed(() => thesePlaces(this.quantity(), this.unit()));
  protected readonly heading = computed(
    () => `${capitalized(this.these())} ${this.one() ? 'is' : 'are'} yours until`,
  );
  /** A few seats are named one by one. */
  protected readonly question = computed(() => {
    const seats = this.seats();
    if (seats.length > 0) {
      return `Give up ${seats.length > MOST_IN_WORDS.seat ? this.these() : seatsName(seats)}?`;
    }
    return `Give up ${this.these()}${this.section() ? ` in ${this.section()}` : ''}?`;
  });
  protected readonly one = computed(() => this.quantity() === 1);

  protected readonly cards = TEST_CARDS;
  protected readonly notice = signal<Notice | undefined>(undefined);
  /** We do not know if the order exists, so nothing else can be done until it is known. */
  protected readonly uncertain = signal(false);
  protected readonly releasing = signal(false);
  /** The answer on its way says more than a check of the hold. */
  private readonly waiting = computed(() => this.paying() || this.releasing());
  private readonly places = computed(() => this.hold(), { equal: samePlaces });
  protected readonly payment = form(
    linkedSignal(() => emptyPayment(this.places())),
    paymentRules(() => this.paying() || this.uncertain()),
  );

  constructor() {
    effect(() => {
      if (this.clock.ended() && !this.waiting()) {
        untracked(() => this.check.emit());
      }
    });
  }

  /** The clock stops while the computer sleeps. */
  protected checkWhenVisible(): void {
    if (document.visibilityState === 'visible' && !this.waiting()) {
      this.check.emit();
    }
  }

  protected pay(event: SubmitEvent): void {
    // Enter leaves the focus in a control that cannot be used while it is sent
    event.submitter?.focus();
    void submit(this.payment, {
      action: async () => {
        this.paying.set(true);
        this.notice.set(undefined);
        await this.finish(await this.send());
        // The page of the purchase can have taken its place
        if (!this.destroyRef.destroyed) {
          this.paying.set(false);
        }
      },
      onInvalid: (payment) => payment().errorSummary()[0]?.fieldTree().focusBoundControl(),
    });
  }

  private send(): Promise<Answer<OrderDetails>> {
    const { attendees, card } = this.payment().value();
    return this.purchases.pay({
      holdId: this.hold().holdId,
      attendees: attendees.map(({ name }) => ({ name: tidy(name) })),
      paymentToken: card,
    });
  }

  private async finish(answer: Answer<OrderDetails>): Promise<void> {
    switch (answer.kind) {
      case 'done':
        await this.router.navigate(['/orders', answer.value.orderId], { replaceUrl: true });
        break;
      case 'rejected':
        this.explain(answer.problem);
        break;
      case 'signed-out':
        this.notice.set('signed-out');
        break;
      case 'not-found':
        this.check.emit();
        break;
      case 'unknown':
        this.uncertain.set(true);
    }
  }

  private explain({ type }: Problem): void {
    this.uncertain.set(type === '/problems/request-in-progress');
    switch (type) {
      case '/problems/hold-expired':
        this.refused.emit('expired');
        break;
      case '/problems/idempotency-key-reused':
        this.refused.emit('started');
        break;
      case '/problems/hold-not-active':
        this.notice.set('changed');
        this.check.emit();
        break;
      case '/problems/request-in-progress':
        break;
      default:
        this.notice.set('not-accepted');
    }
  }

  protected async giveUp(answerOfDialog: string): Promise<void> {
    if (answerOfDialog !== 'give-up') {
      return;
    }
    this.releasing.set(true);
    this.notice.set(undefined);
    const answer = await this.purchases.releaseHold(this.hold().holdId);
    switch (answer.kind) {
      case 'done':
        await this.router.navigate(['/shows', this.showId()], { replaceUrl: true });
        break;
      case 'signed-out':
        this.notice.set('signed-out');
        break;
      case 'unknown':
        this.notice.set('release-unknown');
        break;
      case 'rejected':
      case 'not-found':
        this.check.emit();
    }
    this.releasing.set(false);
  }
}
