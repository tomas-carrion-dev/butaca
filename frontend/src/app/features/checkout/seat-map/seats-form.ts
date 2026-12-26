import { httpResource } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  model,
  output,
  signal,
  viewChild,
  viewChildren,
} from '@angular/core';
import { Router } from '@angular/router';
import type {
  AllowanceDetails,
  SectionAvailability,
  SectionDetails,
  ShowDetails,
} from '../../../core/api/butaca-v1';
import { Button } from '../../../shared/button/button';
import { Message } from '../../../shared/message/message';
import { PricePipe } from '../../../shared/price/price-pipe';
import { StepFocus } from '../../../shared/step-focus/step-focus';
import type { Answer, Problem } from '../answers';
import { HoldAnswer } from '../hold-answer';
import { countPlaces } from '../places';
import { allowanceRequest, Purchases } from '../purchases';
import { limitError, limitReached } from '../quantity-rules';
import { SeatLegend } from './seat-legend';
import { SeatList } from './seat-list';
import { SeatMap } from './seat-map';
import { SeatIds, seatSelection, withoutTaken } from './seat-selection';
import { capitalized, PlacedSeat, seatsName } from './seat-words';

/** Which seats of a numbered section, on the map or in the list, and the button that holds them. */
@Component({
  selector: 'butaca-seats-form',
  imports: [Button, HoldAnswer, Message, PricePipe, SeatLegend, SeatList, SeatMap, StepFocus],
  providers: [Purchases],
  styleUrl: './seats-form.css',
  templateUrl: './seats-form.html',
  host: {
    '(document:visibilitychange)': 'checkWhenVisible()',
    '(focusin)': 'keepFocusInView()',
  },
})
export class SeatsForm {
  readonly show = input.required<ShowDetails>();
  readonly section = input.required<SectionDetails>();
  readonly left = input.required<SectionAvailability>();
  /**
   * From sending the seats until it is known if they are held. Until then the selection cannot
   * change, and the page must not show another availability: these seats would look taken.
   */
  readonly locked = model.required<boolean>();
  /** The free seats may have changed: ask the server for them again. */
  readonly check = output();

  private readonly purchases = inject(Purchases);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;

  protected readonly view = signal<'map' | 'list'>('map');
  protected readonly taken = linkedSignal<SeatIds>(() => new Set(this.left().unavailableSeatIds));
  protected readonly selection = seatSelection(() => ({
    sectionId: this.section().sectionId,
    taken: this.taken(),
  }));
  /** In the order of the section, whatever the order of choosing them was. */
  protected readonly seats = computed(() => this.placed(this.selection().chosen));
  private readonly lost = computed(() => this.placed(this.selection().lost));

  private readonly max = computed(() => this.show().salesPolicy.maxTicketsPerBuyer);
  private readonly allowance = httpResource<AllowanceDetails>(() =>
    allowanceRequest(this.show().showId),
  );
  /** Not knowing what the buyer has left is not a reason to stop: the server decides. */
  protected readonly limit = linkedSignal<AllowanceDetails>(() =>
    this.allowance.hasValue()
      ? this.allowance.value()
      : { maxTicketsPerBuyer: this.max(), remaining: this.max() },
  );
  protected readonly allUsed = computed(() => limitReached(this.limit().maxTicketsPerBuyer));
  protected readonly hint = computed(
    () => `Up to ${this.limit().maxTicketsPerBuyer} per buyer, counting all sections.`,
  );

  /** What the server compares when the same key arrives twice. */
  private readonly content = computed(() =>
    [this.section().sectionId, ...this.seats().map(({ seatId }) => seatId)].join(' '),
  );
  /** Trying again with the same seats is the same request, and other seats are a new one. */
  private readonly key = linkedSignal({
    source: this.content,
    computation: () => crypto.randomUUID(),
  });
  protected readonly answer = linkedSignal<unknown, Answer<unknown> | undefined>({
    source: this.content,
    computation: () => undefined,
  });
  protected readonly sending = linkedSignal({ source: this.content, computation: () => false });
  /** We do not know if the seats are held, so nothing else can be done until it is known. */
  protected readonly uncertain = linkedSignal({ source: this.content, computation: () => false });
  /** Why the last change or the last request was refused. At most one. */
  protected readonly notices = linkedSignal<unknown, readonly { readonly text: string }[]>({
    source: this.content,
    computation: () => [],
  });

  protected readonly quantity = computed(() => countPlaces(this.seats().length, 'seat'));
  protected readonly total = computed(() => {
    const { currency, minorUnits } = this.section().price;
    return { currency, minorUnits: minorUnits * this.seats().length };
  });
  protected readonly lostNews = computed(() => {
    const lost = this.lost();
    const kept = this.seats();
    if (lost.length === 0) {
      return undefined;
    }
    const gone = `${capitalized(seatsName(lost))} ${isOrAre(lost)} no longer available.`;
    return kept.length === 0
      ? `${gone} Choose again.`
      : `${gone} ${capitalized(seatsName(kept))} ${isOrAre(kept)} still selected, but not held yet.`;
  });

  private readonly summary = viewChild<ElementRef<HTMLElement>>('summary');
  private readonly count = viewChild<ElementRef<HTMLElement>>('count');
  private readonly removeButtons = viewChildren<ElementRef<HTMLElement>>('remove');

  constructor() {
    // The summary grows with a message or with more seats, over the seat that has the focus
    effect(() => {
      this.seats();
      this.notices();
      this.answer();
      this.keepFocusInView();
    });
    effect(() => {
      if (this.lost().length > 0) {
        this.recoverFocus(0);
      }
    });
  }

  protected checkWhenVisible(): void {
    if (document.visibilityState === 'visible' && !this.locked()) {
      this.check.emit();
    }
  }

  protected toggle(seatId: string): void {
    if (this.locked()) {
      return;
    }
    const chosen = new Set(this.selection().chosen);
    if (!chosen.delete(seatId)) {
      const { remaining } = this.limit();
      if (chosen.size >= remaining) {
        this.notices.set([{ text: tooMany(remaining) }]);
        return;
      }
      chosen.add(seatId);
    }
    this.selection.set({ chosen, lost: new Set() });
  }

  /** Its button leaves with the seat, so the focus goes to the next one. */
  protected takeOut(seatId: string, index: number): void {
    this.toggle(seatId);
    this.recoverFocus(index);
  }

  protected async hold(): Promise<void> {
    const key = this.key();
    this.sending.set(true);
    this.locked.set(true);
    this.notices.set([]);
    this.answer.set(undefined);
    const answer = await this.purchases.placeHold(key, {
      showId: this.show().showId,
      sectionId: this.section().sectionId,
      seatIds: this.seats().map(({ seatId }) => seatId),
    });
    if (answer.kind === 'done') {
      // Also from another section: the time to pay these seats is running
      await this.router.navigate(['/holds', answer.value.holdId], { replaceUrl: true });
    } else if (answer.kind !== 'left' && key === this.key()) {
      this.finish(answer);
    }
  }

  private finish(answer: Answer<unknown>): void {
    this.answer.set(answer);
    this.sending.set(false);
    if (answer.kind === 'rejected') {
      this.uncertain.set(answer.problem.type === '/problems/request-in-progress');
      this.explain(answer.problem);
    } else if (answer.kind === 'unknown') {
      this.uncertain.set(true);
    }
    // Other answers, such as the end of the session, say nothing about an earlier request
    this.locked.set(this.uncertain());
    if (answer.kind === 'rejected' && answer.problem.type === '/problems/seats-unavailable') {
      this.check.emit();
    }
  }

  private explain(problem: Problem): void {
    if (problem.type === '/problems/seats-unavailable') {
      const refused = new Set(problem.seatIds);
      this.taken.update((taken) => new Set([...taken, ...refused]));
      // Now, because an availability from before the request can be waiting to replace `taken`
      this.selection.update((selection) => withoutTaken(selection, refused));
    }
    if (problem.type === '/problems/purchase-limit-exceeded') {
      this.limit.set(problem);
      this.notices.set([{ text: limitError(problem).message }]);
    }
  }

  private placed(seatIds: SeatIds): readonly PlacedSeat[] {
    return seatIds.size === 0
      ? []
      : this.section().rows.flatMap(({ label, seats }) =>
          seats
            .filter(({ seatId }) => seatIds.has(seatId))
            .map(({ seatId, number }) => ({ seatId, number, row: label })),
        );
  }

  private recoverFocus(index: number): void {
    const recover = () => {
      if (document.activeElement === null || document.activeElement === document.body) {
        (
          this.removeButtons().at(index) ??
          this.removeButtons().at(-1) ??
          this.count()
        )?.nativeElement.focus();
      }
    };
    afterNextRender(recover, { injector: this.injector });
  }

  /** The summary stays over the end of the page, so it can cover what has the focus. */
  protected keepFocusInView(): void {
    const measure = () => {
      const focused = document.activeElement;
      const summary = this.summary()?.nativeElement;
      if (!summary || !this.element.contains(focused) || summary.contains(focused)) {
        return 0;
      }
      const { top, bottom } = focused!.getBoundingClientRect();
      const covered = bottom + focused!.clientHeight / 2 - summary.getBoundingClientRect().top;
      return top < window.innerHeight ? Math.max(covered, 0) : 0;
    };
    const uncover = (covered: number) => {
      if (covered > 0) {
        window.scrollBy(0, covered);
      }
    };
    afterNextRender({ earlyRead: measure, write: uncover }, { injector: this.injector });
  }
}

const isOrAre = (seats: readonly unknown[]) => (seats.length === 1 ? 'is' : 'are');

const tooMany = (remaining: number) =>
  remaining === 1
    ? 'You can choose 1 seat. Take it out first.'
    : `You can choose up to ${remaining} seats. Take one out first.`;
