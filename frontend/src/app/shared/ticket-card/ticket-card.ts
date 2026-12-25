import { Component, input } from '@angular/core';

/** A ticket in two parts: what you get and, behind the tear line, the `stub` with what you pay. */
@Component({
  selector: 'butaca-ticket-card',
  styleUrl: './ticket-card.css',
  host: {
    '[attr.data-tone]': 'tone()',
    '[attr.data-stub]': 'stub()',
  },
  template: `
    <div class="main"><ng-content /></div>
    <div class="stub"><ng-content select="[stub]" /></div>
  `,
})
export class TicketCard {
  /** `mine` only for places that the buyer holds or owns. */
  readonly tone = input<'paper' | 'mine'>('paper');

  /** `torn` when there is nothing left to buy. Say it in the text of the stub too. */
  readonly stub = input<'attached' | 'torn'>('attached');
}
