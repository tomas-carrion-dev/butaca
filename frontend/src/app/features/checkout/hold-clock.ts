import { computed, linkedSignal, Signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { interval, map } from 'rxjs';
import type { ReceivedHold } from './purchases';

const TICK_MS = 250;
const WARNINGS_IN_SECONDS = [300, 120, 60];

// If the server still sees the hold active when the clock ends, this is the pause before asking again
const SHORTEST_MS = 1_000;

export interface HoldClock {
  /** Like "07:42". */
  readonly timeLeft: Signal<string>;
  /** Only for screen readers, and empty until the clock passes one of the warnings. */
  readonly warning: Signal<string>;
  /** The clock is at zero. Only the server knows if the hold expired. */
  readonly ended: Signal<boolean>;
}

/**
 * Counts from the time of the server and from the moment when its answer arrived. The time of the
 * device can be wrong, so it is never used.
 */
export function holdClock(received: Signal<ReceivedHold>): HoldClock {
  const now = toSignal(interval(TICK_MS).pipe(map(() => performance.now())), { initialValue: 0 });
  const endsAt = computed(() => {
    const { hold, receivedAt } = received();
    const left = Date.parse(hold.expiresAt) - Date.parse(hold.serverTime);
    return receivedAt + Math.max(left, SHORTEST_MS);
  });
  const seconds = computed(() => {
    // Right after an answer, the last tick is older than it
    const elapsedFrom = Math.max(now(), received().receivedAt);
    return Math.max(0, Math.ceil((endsAt() - elapsedFrom) / 1_000));
  });
  return {
    timeLeft: computed(() => `${twoDigits(seconds() / 60)}:${twoDigits(seconds() % 60)}`),
    warning: warningAt(seconds),
    ended: computed(() => seconds() === 0),
  };
}

const twoDigits = (value: number) => String(Math.floor(value)).padStart(2, '0');

function warningAt(seconds: Signal<number>): Signal<string> {
  return linkedSignal<number, string>({
    source: seconds,
    computation: (left, previous) => {
      const before = previous?.source ?? left;
      const passed = WARNINGS_IN_SECONDS.some((warning) => before > warning && left <= warning);
      // At zero there is nothing to warn about: the server says what happened
      if (!passed || left === 0) {
        return previous?.value ?? '';
      }
      const minutes = Math.ceil(left / 60);
      return `${minutes} ${minutes === 1 ? 'minute' : 'minutes'} left to pay`;
    },
  });
}
