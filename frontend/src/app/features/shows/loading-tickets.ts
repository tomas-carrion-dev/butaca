import { Component } from '@angular/core';
import { TicketCard } from '../../shared/ticket-card/ticket-card';

/** Blank tickets while the real ones arrive. The page says in words that it is loading. */
@Component({
  selector: 'butaca-loading-tickets',
  imports: [TicketCard],
  styleUrl: './loading-tickets.css',
  host: { 'aria-hidden': 'true' },
  template: `
    <butaca-ticket-card />
    <butaca-ticket-card />
    <butaca-ticket-card />
  `,
})
export class LoadingTickets {}
