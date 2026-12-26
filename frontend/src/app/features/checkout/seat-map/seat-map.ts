import { Component, ElementRef, inject, input, linkedSignal, output } from '@angular/core';
import type { SeatRow as Row } from '../../../core/api/butaca-v1';
import { SeatRow } from './seat-row';
import type { SeatIds } from './seat-selection';

/** Where a seat is on the map, counting from 0. It is not the number of the seat. */
interface Position {
  readonly row: number;
  readonly seat: number;
}

const MOVES: Record<string, (from: Position) => Position> = {
  ArrowLeft: ({ row, seat }) => ({ row, seat: seat - 1 }),
  ArrowRight: ({ row, seat }) => ({ row, seat: seat + 1 }),
  ArrowUp: ({ row, seat }) => ({ row: row - 1, seat }),
  ArrowDown: ({ row, seat }) => ({ row: row + 1, seat }),
  Home: ({ row }) => ({ row, seat: 0 }),
  End: ({ row }) => ({ row, seat: Infinity }),
};

const within = (value: number, length: number) => Math.min(Math.max(value, 0), length - 1);

/**
 * The seats as a grid with one stop for Tab. Its two listeners serve all the seats, because one
 * section can have thousands.
 */
@Component({
  selector: 'butaca-seat-map',
  imports: [SeatRow],
  styleUrl: './seat-map.css',
  host: {
    role: 'grid',
    'aria-multiselectable': 'true',
    '[attr.aria-label]': "'Seats in ' + name()",
    '[attr.aria-disabled]': 'locked() || null',
    '(click)': 'click($event)',
    '(keydown)': 'press($event)',
  },
  template: `
    @for (row of rows(); track row.label) {
      <butaca-seat-row
        [attr.data-row]="$index"
        [row]="row"
        [chosen]="chosen()"
        [taken]="taken()"
        [reachable]="reachable().row === $index ? reachable().seat : undefined"
      />
    }
  `,
})
export class SeatMap {
  readonly name = input.required<string>();
  readonly rows = input.required<readonly Row[]>();
  readonly chosen = input.required<SeatIds>();
  readonly taken = input.required<SeatIds>();
  readonly locked = input.required<boolean>();
  /** The id of a free seat, to choose it or to take it out. */
  readonly toggled = output<string>();

  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  protected readonly reachable = linkedSignal<readonly Row[], Position>({
    source: this.rows,
    computation: () => ({ row: 0, seat: 0 }),
  });

  protected click({ target }: Event): void {
    const position = positionOf(target);
    if (position) {
      this.reachable.set(position);
      this.toggle(position);
    }
  }

  protected press(event: KeyboardEvent): void {
    const position = positionOf(event.target);
    if (!position || event.altKey || event.ctrlKey || event.metaKey) {
      return;
    }
    if (event.key === ' ' || event.key === 'Enter') {
      event.preventDefault();
      if (!event.repeat) {
        this.toggle(position);
      }
    } else if (event.key in MOVES) {
      event.preventDefault();
      this.goTo(MOVES[event.key](position));
    }
  }

  private toggle({ row, seat }: Position): void {
    const { seatId } = this.rows()[row].seats[seat];
    if (!this.locked() && !this.taken().has(seatId)) {
      this.toggled.emit(seatId);
    }
  }

  private goTo(wanted: Position): void {
    const row = within(wanted.row, this.rows().length);
    const seat = within(wanted.seat, this.rows()[row].seats.length);
    this.reachable.set({ row, seat });
    const next = this.element.querySelector<HTMLElement>(
      `[data-row="${row}"] [data-seat="${seat}"]`,
    );
    next?.focus();
    // Chrome does not scroll to a focused element that is already partly in view
    next?.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  }
}

function positionOf(target: EventTarget | null): Position | undefined {
  const seat = (target as Element).closest<HTMLElement>('[data-seat]');
  const row = seat?.closest<HTMLElement>('[data-row]');
  return seat && row
    ? { row: Number(row.dataset['row']), seat: Number(seat.dataset['seat']) }
    : undefined;
}
