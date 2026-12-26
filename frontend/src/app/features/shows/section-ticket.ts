import { Component, computed, input } from '@angular/core';
import type { SectionDetails } from '../../core/api/butaca-v1';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { PricePipe } from '../../shared/price/price-pipe';

/** One section of a show: what kind of place it sells, how many are left and the price. */
@Component({
  selector: 'butaca-section-ticket',
  imports: [PricePipe, TicketCard],
  styleUrl: './section-ticket.css',
  template: `
    <butaca-ticket-card [state]="soldOut() ? 'sold-out' : 'available'">
      <h2>{{ section().name }}</h2>
      <p>{{ places() }}</p>
      @if (available() !== undefined && !soldOut()) {
        <p class="left">{{ available() }} of {{ section().capacity }} left</p>
      }
      <p stub>
        @if (soldOut()) {
          <strong>Sold out</strong>
        } @else {
          <strong>{{ section().price | butacaPrice }}</strong> per {{ unit() }}
        }
      </p>
    </butaca-ticket-card>
  `,
})
export class SectionTicket {
  readonly section = input.required<SectionDetails>();
  /** Not known while it loads, or when it could not be loaded. */
  readonly available = input<number>();

  protected readonly soldOut = computed(() => this.available() === 0);
  private readonly numbered = computed(() => this.section().kind === 'NUMBERED');
  protected readonly unit = computed(() => (this.numbered() ? 'seat' : 'place'));

  protected readonly places = computed(() => {
    const rows = this.section().rows.length;
    return this.numbered()
      ? `${rows} ${rows === 1 ? 'row' : 'rows'} of numbered seats`
      : 'Standing, no assigned place';
  });
}
