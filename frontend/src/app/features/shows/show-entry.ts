import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { ShowSummary } from '../../core/api/butaca-v1';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { PricePipe } from '../../shared/price/price-pipe';
import { salesStatus } from './sales-status';
import { ZonePipe } from '../../shared/zone/zone-pipe';

/** One show of the list. The link of the title covers the whole ticket. */
@Component({
  selector: 'butaca-show-entry',
  imports: [DatePipe, PricePipe, RouterLink, TicketCard, ZonePipe],
  styleUrl: './show-entry.css',
  template: `
    <butaca-ticket-card>
      <div class="show">
        <time class="date" [attr.datetime]="show().startsAt">
          <span class="day">{{ show().startsAt | date: 'd' }}</span>
          {{ show().startsAt | date: 'MMMM' }}
        </time>
        <div class="what">
          <h2>
            <a [routerLink]="['/shows', show().showId]">{{ show().title }}</a>
          </h2>
          <p class="time">
            {{ show().startsAt | date: 'EEE HH:mm' }} {{ show().startsAt | butacaZone }}
          </p>
          <p class="venue">{{ show().venue }}</p>
        </div>
      </div>
      <div stub>
        @if (beforeSales()) {
          <p>
            Sales open {{ show().salesOpenAt | date: 'EEE d MMM, HH:mm' }}
            {{ show().salesOpenAt | butacaZone }}
          </p>
        }
        <p>
          From <strong>{{ show().lowestPrice | butacaPrice }}</strong>
        </p>
      </div>
    </butaca-ticket-card>
  `,
})
export class ShowEntry {
  readonly show = input.required<ShowSummary>();
  protected readonly beforeSales = computed(
    () => salesStatus(this.show(), Date.now()) === 'not-open',
  );
}
