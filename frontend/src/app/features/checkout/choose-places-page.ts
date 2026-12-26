import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { showAvailability, showDetails } from '../../core/api/show-queries';
import { Button } from '../../shared/button/button';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { failureOf } from '../../core/api/failures';
import { pageTitle } from '../../shared/page-title/page-title';
import { QuantityForm } from './quantity-form';
import { ShowLine } from './show-line';
import { StepFailure } from './step-failure';
import { StepFocus } from '../../shared/step-focus/step-focus';

@Component({
  selector: 'butaca-choose-places-page',
  imports: [
    Button,
    LoadFailure,
    LoadingTickets,
    QuantityForm,
    RouterLink,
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
        @if (section.kind === 'NUMBERED') {
          <h1 butacaStepFocus>{{ section.name }} has numbered seats</h1>
          <p>In this section you choose each seat, and that is not possible here yet.</p>
          <p><a [routerLink]="['/shows', show.showId]">Back to the show</a></p>
        } @else {
          <h1 butacaStepFocus>How many places in {{ section.name }}?</h1>
          <p><butaca-show-line [show]="show" /></p>
          @if (availability.error()) {
            <butaca-load-failure
              [retrying]="availability.isLoading()"
              (retry)="availability.reload()"
            >
              We could not check how many places are left.
            </butaca-load-failure>
          }
          <butaca-ticket-card [state]="soldOut() ? 'sold-out' : 'available'">
            <p>Standing, no assigned place</p>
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
  protected readonly available = computed(() =>
    this.availability.hasValue()
      ? this.availability.value().sections.find(({ sectionId }) => sectionId === this.sectionId())
          ?.available
      : undefined,
  );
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
