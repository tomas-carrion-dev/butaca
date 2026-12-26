import { Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { form, FormField, FormRoot, submit } from '@angular/forms/signals';
import { Router } from '@angular/router';
import type { SectionDetails, ShowDetails } from '../../core/api/butaca-v1';
import { Button } from '../../shared/button/button';
import { Field, Input } from '../../shared/field/field';
import { Message } from '../../shared/message/message';
import { PricePipe } from '../../shared/price/price-pipe';
import type { Answer } from './answers';
import { HoldAnswer } from './hold-answer';
import { countPlaces } from './places';
import { Purchases } from './purchases';
import { limitError, limitReached, NONE_LEFT, quantityRules } from './quantity-rules';
import { StepFocus } from '../../shared/step-focus/step-focus';

/** How many places of a section without numbers, and the button that holds them. */
@Component({
  selector: 'butaca-quantity-form',
  imports: [Button, Field, FormField, FormRoot, HoldAnswer, Input, Message, PricePipe, StepFocus],
  providers: [Purchases],
  styleUrl: './quantity-form.css',
  template: `
    <p>
      <strong>{{ section().price | butacaPrice }}</strong> per place
    </p>
    @if (noneLeft()) {
      <p butacaStepFocus>{{ allUsed() }}</p>
    } @else {
      <form [formRoot]="places" (submit)="hold($event)">
        <butaca-field controlId="quantity" label="How many places" [hint]="hint()">
          <div class="stepper" [inert]="places().submitting()">
            <button
              type="button"
              class="butaca-button quiet"
              aria-label="One place fewer"
              [attr.aria-disabled]="quantity() <= 1 || null"
              (click)="change(-1)"
            >
              −
            </button>
            <input
              butacaInput
              type="number"
              inputmode="numeric"
              autocomplete="off"
              [formField]="places.quantity"
            />
            <button
              type="button"
              class="butaca-button quiet"
              aria-label="One place more"
              (click)="change(1)"
            >
              +
            </button>
          </div>
        </butaca-field>
        <p class="only-heard" aria-live="polite">{{ stepped() }}</p>
        <button butacaButton [sending]="places().submitting()">
          @if (places().submitting()) {
            Holding {{ count() }}
          } @else if (total(); as total) {
            Hold {{ count() }} for {{ total | butacaPrice }}
          } @else {
            Hold places
          }
        </button>
        <div aria-live="polite">
          @if (answer()?.kind === 'unknown') {
            <butaca-message kind="info">
              No answer arrived, so we do not know if the places are held. Try again with the same
              number: they are never held twice.
            </butaca-message>
          }
        </div>
        <butaca-hold-answer [answer]="answer()" />
      </form>
    }
  `,
})
export class QuantityForm {
  readonly show = input.required<ShowDetails>();
  readonly section = input.required<SectionDetails>();
  /** The places left are fewer than the page says. */
  readonly stockChanged = output();

  private readonly purchases = inject(Purchases);
  private readonly router = inject(Router);

  private readonly model = signal<{ quantity: number | null }>({ quantity: 1 });
  protected readonly places = form(
    this.model,
    quantityRules(() => this.show().showId),
  );

  /** Zero while what is written is not a number of places. */
  protected readonly quantity = computed(() => {
    const { quantity } = this.model();
    return quantity !== null && Number.isInteger(quantity) && quantity > 0 ? quantity : 0;
  });
  /** What the server compares when the same key arrives twice. */
  private readonly content = computed(
    () => `${this.show().showId} ${this.section().sectionId} ${this.quantity()}`,
  );
  /** Trying again with the same number is the same request, and another number is a new one. */
  private readonly key = linkedSignal({
    source: this.content,
    computation: () => crypto.randomUUID(),
  });
  protected readonly answer = linkedSignal<unknown, Answer<unknown> | undefined>({
    source: this.content,
    computation: () => undefined,
  });

  protected readonly noneLeft = computed(() =>
    this.places
      .quantity()
      .errors()
      .some(({ kind }) => kind === NONE_LEFT),
  );
  protected readonly allUsed = computed(() =>
    limitReached(this.show().salesPolicy.maxTicketsPerBuyer),
  );
  protected readonly hint = computed(
    () => `Up to ${this.show().salesPolicy.maxTicketsPerBuyer} per buyer, counting all sections.`,
  );
  protected readonly count = computed(() => countPlaces(this.quantity()));
  protected readonly total = computed(() => {
    const { currency, minorUnits } = this.section().price;
    return this.quantity() && { currency, minorUnits: minorUnits * this.quantity() };
  });
  /** The buttons change a number that a screen reader is not on. */
  protected readonly stepped = signal('');

  protected change(step: number): void {
    const quantity = Math.max(1, this.quantity() + step);
    this.model.set({ quantity });
    this.places.quantity().markAsTouched();
    this.stepped.set(countPlaces(quantity));
  }

  protected hold(event: SubmitEvent): void {
    // Enter leaves the focus in the number, which cannot be changed while it is sent
    event.submitter?.focus();
    void submit(this.places, {
      action: () => this.send(),
      onInvalid: () => this.places.quantity().focusBoundControl(),
    });
  }

  private async send() {
    const answer = await this.purchases.placeHold(this.key(), {
      showId: this.show().showId,
      sectionId: this.section().sectionId,
      quantity: this.quantity(),
    });
    this.answer.set(answer);
    if (answer.kind === 'done') {
      await this.router.navigate(['/holds', answer.value.holdId], { replaceUrl: true });
    }
    if (answer.kind !== 'rejected') {
      return undefined;
    }
    if (answer.problem.type === '/problems/not-enough-stock') {
      this.stockChanged.emit();
    }
    if (answer.problem.type === '/problems/purchase-limit-exceeded') {
      this.places.quantity().reloadValidation();
      return { ...limitError(answer.problem), fieldTree: this.places.quantity };
    }
    return undefined;
  }
}
