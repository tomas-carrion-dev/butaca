import { Component, computed, input, linkedSignal } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { ShowAvailability } from '../../core/api/butaca-v1';
import { showAvailability, showDetails } from '../../core/api/show-queries';
import { Button } from '../../shared/button/button';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { failureOf } from '../../core/api/failures';
import { pageTitle } from '../../shared/page-title/page-title';
import { QuantityForm } from './quantity-form';
import { SeatsForm } from './seat-map/seats-form';
import { ShowLine } from './show-line';
import { StepFailure } from './step-failure';
import { StepFocus } from '../../shared/step-focus/step-focus';

interface KnownAvailability {
  readonly showId: string;
  readonly locked: boolean;
  readonly arrived?: ShowAvailability;
}

@Component({
  selector: 'butaca-choose-places-page',
  imports: [
    Button,
    LoadFailure,
    LoadingTickets,
    QuantityForm,
    RouterLink,
    SeatsForm,
    ShowLine,
    StepFailure,
    StepFocus,
    TicketCard,
  ],
  styleUrls: ['./step.css', './choose-places-page.css'],
  template: `
    @if (failure(); as failure) {
      <butaca-step-failure
        subject="show"
        [failure]="failure"
        [retrying]="details.isLoading()"
        (retry)="retry()"
      />
    } @else if (show(); as show) {
      @if (section(); as section) {
        <h1 butacaStepFocus>
          {{ numbered() ? 'Which seats' : 'How many places' }} in {{ section.name }}?
        </h1>
        <p><butaca-show-line [show]="show" /></p>
        @if (availability.error() && !locked()) {
          <butaca-load-failure
            [retrying]="availability.isLoading()"
            (retry)="availability.reload()"
          >
            We could not check
            {{ numbered() ? 'which seats are free' : 'how many places are left' }}.
          </butaca-load-failure>
        }
        @if (numbered() && !soldOut()) {
          @if (left(); as left) {
            <butaca-seats-form
              [show]="show"
              [section]="section"
              [left]="left"
              [(locked)]="locked"
              (check)="availability.reload()"
            />
          } @else if (!availability.error()) {
            <p role="status">Loading the seats</p>
          }
        } @else {
          <butaca-ticket-card [state]="soldOut() ? 'sold-out' : 'available'">
            <p>{{ numbered() ? 'Numbered seats' : 'Standing, no assigned place' }}</p>
            <p class="left" aria-live="polite">
              @if (available() !== undefined && !soldOut()) {
                {{ available() }} of {{ section.capacity }} left
              }
            </p>
            @if (soldOut()) {
              <div stub class="sold-out">
                <p butacaStepFocus class="left">Sold out</p>
                <p>Places come back when someone gives theirs up or runs out of time.</p>
                <button
                  type="button"
                  butacaButton
                  variant="quiet"
                  [sending]="availability.isLoading()"
                  (click)="availability.reload()"
                >
                  {{ availability.isLoading() ? 'Checking' : 'Check again' }}
                </button>
              </div>
            } @else {
              <butaca-quantity-form
                stub
                [show]="show"
                [section]="section"
                (stockChanged)="availability.reload()"
              />
            }
          </butaca-ticket-card>
        }
      } @else {
        <h1 butacaStepFocus>We could not find this section</h1>
        <p>
          <a [routerLink]="['/shows', show.showId]">See the sections of {{ show.title }}</a>
        </p>
      }
    } @else {
      <div role="status"><h1 butacaStepFocus>Loading the section</h1></div>
      <butaca-loading-tickets />
    }
  `,
})
export class ChoosePlacesPage {
  /** From the address. */
  readonly showId = input.required<string>();
  readonly sectionId = input.required<string>();

  protected readonly details = showDetails(this.showId);
  protected readonly availability = showAvailability(this.showId);

  protected readonly failure = computed(() => failureOf(this.details.error()));
  protected readonly show = computed(() =>
    this.details.hasValue() ? this.details.value() : undefined,
  );
  protected readonly section = computed(() =>
    this.show()?.sections.find(({ sectionId }) => sectionId === this.sectionId()),
  );
  protected readonly numbered = computed(() => this.section()?.kind === 'NUMBERED');

  /** The seats on their way to be held, or that can be held already, would look taken by others. */
  protected readonly locked = linkedSignal({ source: this.sectionId, computation: () => false });
  /** The last availability that arrived. It does not change while the seats are locked. */
  private readonly known = linkedSignal<KnownAvailability, ShowAvailability | undefined>({
    source: () => ({
      showId: this.showId(),
      locked: this.locked(),
      arrived: this.availability.hasValue() ? this.availability.value() : undefined,
    }),
    computation: ({ showId, locked, arrived }, previous) =>
      previous?.source.showId === showId && (locked || !arrived) ? previous.value : arrived,
  });
  protected readonly left = computed(() =>
    this.known()?.sections.find(({ sectionId }) => sectionId === this.sectionId()),
  );
  protected readonly available = computed(() => this.left()?.available);
  protected readonly soldOut = computed(() => this.available() === 0);

  constructor() {
    pageTitle(() =>
      this.failure() === 'not-found' || (this.show() && !this.section())
        ? 'Not found'
        : 'Choose your places',
    );
  }

  protected retry(): void {
    this.details.reload();
    if (this.availability.error()) {
      this.availability.reload();
    }
  }
}
