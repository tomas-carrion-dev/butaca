import { Component, input, output } from '@angular/core';
import type { TicketDetails } from '../../core/api/butaca-v1';
import { Button } from '../../shared/button/button';
import { Seat } from '../../shared/seat/seat';
import { TicketCard } from '../../shared/ticket-card/ticket-card';
import { TicketCode } from './ticket-code';

/** One ticket of the list, with its code when it is open. */
@Component({
  selector: 'butaca-ticket-entry',
  imports: [Button, Seat, TicketCard, TicketCode],
  styleUrl: './ticket-entry.css',
  template: `
    <butaca-ticket-card state="mine">
      <div class="place">
        @if (ticket().seat; as seat) {
          <butaca-seat [row]="seat.row" [number]="seat.number" />
        } @else {
          <p class="standing">Standing, no assigned place</p>
        }
        <p class="attendee" [id]="'attendee-' + ticket().ticketId">{{ ticket().attendeeName }}</p>
      </div>
      <div stub>
        @if (ticket().status === 'USED') {
          <p class="used">Already used</p>
        } @else {
          <button
            type="button"
            butacaButton
            [variant]="open() ? 'quiet' : 'primary'"
            [attr.aria-expanded]="open()"
            [attr.aria-describedby]="'attendee-' + ticket().ticketId"
            (click)="toggled.emit()"
          >
            {{ open() ? 'Hide code' : 'Show code' }}
          </button>
          @if (open()) {
            <butaca-ticket-code [ticket]="ticket()" (outdated)="outdated.emit()" />
          }
        }
      </div>
    </butaca-ticket-card>
  `,
})
export class TicketEntry {
  readonly ticket = input.required<TicketDetails>();
  readonly open = input.required<boolean>();
  readonly toggled = output();
  /** The list is not up to date: the ticket is no longer in this account. */
  readonly outdated = output();
}
