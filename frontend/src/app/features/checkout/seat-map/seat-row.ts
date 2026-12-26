import { Component, computed, input, Signal } from '@angular/core';
import type { SeatRow as Row } from '../../../core/api/butaca-v1';
import type { SeatIds } from './seat-selection';

const sameItems = (one: SeatIds, other: SeatIds) =>
  one.size === other.size && [...one].every((item) => other.has(item));

/**
 * One row of the map. It keeps only its part of the selection, so choosing a seat renders its row
 * and not the others.
 */
@Component({
  selector: 'butaca-seat-row',
  styleUrls: ['./seat-shape.css', './seat-row.css'],
  host: { role: 'row' },
  template: `
    <span class="label" role="rowheader" [attr.aria-label]="'Row ' + row().label">{{
      row().label
    }}</span>
    @for (seat of seats(); track seat.seatId) {
      <span
        class="seat"
        role="gridcell"
        [attr.data-seat]="$index"
        [attr.aria-label]="seat.name"
        [attr.aria-selected]="seat.chosen"
        [attr.aria-disabled]="seat.taken || null"
        [attr.tabindex]="$index === reachable() ? 0 : -1"
        >{{ seat.number }}</span
      >
    }
  `,
})
export class SeatRow {
  readonly row = input.required<Row>();
  readonly chosen = input.required<SeatIds>();
  readonly taken = input.required<SeatIds>();
  /** The position of the seat that Tab reaches, if it is in this row. */
  readonly reachable = input<number>();

  private readonly chosenHere = this.onlyHere(this.chosen);
  private readonly takenHere = this.onlyHere(this.taken);

  protected readonly seats = computed(() =>
    this.row().seats.map(({ seatId, number }) => {
      const taken = this.takenHere().has(seatId);
      const name = `Row ${this.row().label}, seat ${number}`;
      return {
        seatId,
        number,
        taken,
        chosen: this.chosenHere().has(seatId),
        name: taken ? `${name}, taken` : name,
      };
    }),
  );

  private onlyHere(all: Signal<SeatIds>): Signal<SeatIds> {
    return computed(
      () => {
        const here = this.row().seats.map(({ seatId }) => seatId);
        return new Set(here.filter((seatId) => all().has(seatId)));
      },
      { equal: sameItems },
    );
  }
}
