import { Component } from '@angular/core';

/** What each look of a seat means on the map. */
@Component({
  selector: 'butaca-seat-legend',
  styleUrls: ['./seat-shape.css', './seat-legend.css'],
  template: `
    <ul>
      <li><span class="seat" aria-hidden="true">1</span>Free</li>
      <li><span class="seat" aria-selected="true" aria-hidden="true">2</span>Chosen</li>
      <li><span class="seat" aria-disabled="true" aria-hidden="true">3</span>Taken</li>
    </ul>
  `,
})
export class SeatLegend {}
