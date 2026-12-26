import { Component, computed, input, linkedSignal, output } from '@angular/core';
import type { SeatRow as Row } from '../../../core/api/butaca-v1';
import type { SeatIds } from './seat-selection';

/** The same seats as the map, one row at a time and only with native controls. */
@Component({
  selector: 'butaca-seat-list',
  styleUrl: './seat-list.css',
  template: `
    <div>
      <label for="row">Row</label>
      <select id="row" class="butaca-input" (change)="shown.set($any($event.target).selectedIndex)">
        @for (option of options(); track option.label) {
          <option [selected]="$index === shown()">
            {{ option.label }}, {{ option.free }} free
          </option>
        }
      </select>
    </div>
    <fieldset>
      <legend>Row {{ row().label }}</legend>
      @for (seat of seats(); track seat.seatId) {
        <label [class.taken]="seat.taken">
          <!-- The box shows the selection, which can refuse the change -->
          <input
            type="checkbox"
            [checked]="seat.chosen"
            [disabled]="locked() || seat.taken"
            (click)="$event.preventDefault(); toggled.emit(seat.seatId)"
          />
          Seat {{ seat.number }}{{ seat.taken ? ', taken' : '' }}
        </label>
      }
    </fieldset>
  `,
})
export class SeatList {
  readonly rows = input.required<readonly Row[]>();
  readonly chosen = input.required<SeatIds>();
  readonly taken = input.required<SeatIds>();
  readonly locked = input.required<boolean>();
  /** The id of a free seat, to choose it or to take it out. */
  readonly toggled = output<string>();

  /** The position of the row in the section. */
  protected readonly shown = linkedSignal({ source: this.rows, computation: () => 0 });
  protected readonly row = computed(() => this.rows()[this.shown()]);
  protected readonly seats = computed(() =>
    this.row().seats.map(({ seatId, number }) => ({
      seatId,
      number,
      chosen: this.chosen().has(seatId),
      taken: this.taken().has(seatId),
    })),
  );
  protected readonly options = computed(() =>
    this.rows().map(({ label, seats }) => ({
      label,
      free: seats.filter(({ seatId }) => !this.taken().has(seatId)).length,
    })),
  );
}
