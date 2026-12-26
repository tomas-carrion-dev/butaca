import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, input } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { salesStatus } from './sales-status';
import { SectionTicket } from './section-ticket';
import { showAvailability, showDetails } from '../../core/api/show-queries';
import { ZonePipe } from '../../shared/zone/zone-pipe';

// 400 is the answer to an address whose id is not even an id
const NOT_FOUND = [400, 404];

@Component({
  selector: 'butaca-show-page',
  imports: [DatePipe, LoadFailure, LoadingTickets, RouterLink, SectionTicket, ZonePipe],
  styleUrl: './show-page.css',
  template: `
    @if (show(); as show) {
      <header>
        <h1>{{ show.title }}</h1>
        <p>
          <time [attr.datetime]="show.startsAt"
            >{{ show.startsAt | date: 'EEEE d MMMM y, HH:mm' }}
            {{ show.startsAt | butacaZone }}</time
          >
          <br />{{ show.venue }}
        </p>
        <p>
          <strong>Up to {{ limit() }} each,</strong> counting all sections
        </p>
        @switch (sales()) {
          @case ('not-open') {
            <p class="notice">
              Sales open {{ show.salesPolicy.salesOpenAt | date: 'EEEE d MMMM, HH:mm' }}
              {{ show.salesPolicy.salesOpenAt | butacaZone }}
            </p>
          }
          @case ('closed') {
            <p class="notice">Sales are closed</p>
          }
        }
        <div aria-live="polite">
          @if (soldOut()) {
            <p class="notice">Sold out. Places can come back if a hold expires.</p>
          }
        </div>
      </header>
      @if (availability.error()) {
        <butaca-load-failure [retrying]="availability.isLoading()" (retry)="availability.reload()">
          We could not check how many places are left.
        </butaca-load-failure>
      }
      <ul>
        @for (section of show.sections; track section.sectionId) {
          <li>
            <butaca-section-ticket
              [section]="section"
              [available]="left().get(section.sectionId)"
              [showId]="show.showId"
              [onSale]="sales() === 'open'"
            />
          </li>
        }
      </ul>
    } @else if (notFound()) {
      <h1>We could not find this show</h1>
      <p><a routerLink="/">See all the shows</a></p>
    } @else if (details.error()) {
      <h1>This show did not load</h1>
      <butaca-load-failure [retrying]="details.isLoading()" (retry)="retry()">
        We could not load the show. It can be your connection or our server.
      </butaca-load-failure>
    } @else {
      <div role="status"><h1>Loading the show</h1></div>
      <butaca-loading-tickets />
    }
  `,
})
export class ShowPage {
  /** From the address. */
  readonly showId = input.required<string>();

  protected readonly details = showDetails(this.showId);
  protected readonly availability = showAvailability(this.showId);

  protected readonly show = computed(() =>
    this.details.hasValue() ? this.details.value() : undefined,
  );
  protected readonly notFound = computed(() => {
    const error = this.details.error();
    return error instanceof HttpErrorResponse && NOT_FOUND.includes(error.status);
  });

  protected readonly limit = computed(() => {
    const tickets = this.show()?.salesPolicy.maxTicketsPerBuyer;
    return `${tickets} ${tickets === 1 ? 'ticket' : 'tickets'}`;
  });

  protected readonly sales = computed(() => {
    const show = this.show();
    return show && salesStatus({ ...show.salesPolicy, startsAt: show.startsAt }, Date.now());
  });

  /** Places left in each section, as far as we know. */
  protected readonly left = computed(() => {
    const sections = this.availability.hasValue() ? this.availability.value().sections : [];
    return new Map(sections.map(({ sectionId, available }) => [sectionId, available]));
  });

  protected readonly soldOut = computed(() => {
    const sections = this.show()?.sections ?? [];
    return (
      this.sales() !== 'closed' &&
      sections.length > 0 &&
      sections.every(({ sectionId }) => this.left().get(sectionId) === 0)
    );
  });

  constructor() {
    const title = inject(Title);
    effect(() => {
      const name = this.show()?.title ?? (this.notFound() ? 'Show not found' : 'Show');
      title.setTitle(`${name} | Butaca`);
    });
  }

  protected retry(): void {
    this.details.reload();
    if (this.availability.error()) {
      this.availability.reload();
    }
  }
}
