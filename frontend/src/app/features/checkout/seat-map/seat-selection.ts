import { linkedSignal, WritableSignal } from '@angular/core';

export type SeatIds = ReadonlySet<string>;

export interface Selection {
  readonly chosen: SeatIds;
  /** They were chosen, but they stopped being free. */
  readonly lost: SeatIds;
}

export interface SeatsOfSection {
  readonly sectionId: string;
  readonly taken: SeatIds;
}

const NOTHING: Selection = { chosen: new Set(), lost: new Set() };

/** Starts empty in each section. When other seats are taken, it keeps the ones that are still free. */
export function seatSelection(source: () => SeatsOfSection): WritableSignal<Selection> {
  return linkedSignal<SeatsOfSection, Selection>({
    source,
    computation: ({ sectionId, taken }, previous) =>
      previous?.source.sectionId === sectionId ? withoutTaken(previous.value, taken) : NOTHING,
  });
}

export function withoutTaken(selection: Selection, taken: SeatIds): Selection {
  const lost = [...selection.chosen].filter((seatId) => taken.has(seatId));
  return lost.length === 0
    ? selection
    : {
        chosen: new Set([...selection.chosen].filter((seatId) => !taken.has(seatId))),
        lost: new Set([...selection.lost, ...lost]),
      };
}
