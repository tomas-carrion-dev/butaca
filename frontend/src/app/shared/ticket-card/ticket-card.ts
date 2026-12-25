import { Component, input } from '@angular/core';

/** A ticket in two parts: what you get and, behind the tear line, the `stub` with what you pay. */
@Component({
  selector: 'butaca-ticket-card',
  styleUrl: './ticket-card.css',
  host: {
    '[attr.data-state]': 'state()',
  },
  template: `
    <div class="main"><ng-content /></div>
    <div class="stub"><ng-content select="[stub]" /></div>
  `,
})
export class TicketCard {
  /**
   * `mine` only for places that the buyer holds or owns. `sold-out` tears the stub off: say it in
   * the text of the stub too.
   */
  readonly state = input<'available' | 'mine' | 'sold-out'>('available');
}
