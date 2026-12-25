import { Component, input } from '@angular/core';

/** Where to sit, as printed on the ticket. Only for one numbered seat. */
@Component({
  selector: 'butaca-seat',
  styleUrl: './seat.css',
  template: `
    <dl>
      <dt>Row</dt>
      <dd>{{ row() }}</dd>
      <dt>Seat</dt>
      <dd class="seat">{{ number() }}</dd>
    </dl>
  `,
})
export class Seat {
  readonly row = input.required<string>();
  readonly number = input.required<number>();
}
