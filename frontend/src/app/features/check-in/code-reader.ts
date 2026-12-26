import { inject, Injectable, OnDestroy, signal } from '@angular/core';
import { Router } from '@angular/router';
import { CheckInResult, TicketCheck } from './ticket-check';

/** Far more than anyone reads while one answer arrives. */
export const MAX_WAITING = 20;

interface Scan {
  readonly code: string;
  readonly showId: string;
}

interface Reading {
  readonly id: number;
  readonly result: CheckInResult;
}

/** Checks the codes one by one, in the order in which they were read. */
@Injectable()
export class CodeReader implements OnDestroy {
  private readonly ticketCheck = inject(TicketCheck);
  private readonly router = inject(Router);

  private readonly shown = signal<readonly Reading[]>([]);
  private readonly busy = signal(false);
  /** A new list after each reset, so an answer that arrives late knows that nobody waits for it. */
  private waiting: Scan[] = [];
  private startsAgain = true;
  private lastId = 0;

  /**
   * The last result first. Codes read without waiting for the answer keep all their results on the
   * page: otherwise a rejection could disappear behind the next person before anyone sees it.
   */
  readonly readings = this.shown.asReadonly();
  readonly checking = this.busy.asReadonly();

  read(code: string, showId: string): void {
    const scan = { code, showId };
    if (!this.busy()) {
      this.startsAgain = true;
      void this.checkAll(scan, this.waiting);
    } else if (this.waiting.length < MAX_WAITING) {
      this.waiting.push(scan);
    } else {
      this.show({ kind: 'unknown' });
    }
  }

  /** Forgets the results and the codes that wait. The answer on its way is ignored. */
  reset(): void {
    this.waiting = [];
    this.shown.set([]);
    this.busy.set(false);
  }

  ngOnDestroy(): void {
    this.reset();
  }

  private async checkAll(first: Scan, waiting: Scan[]): Promise<void> {
    this.busy.set(true);
    for (let scan: Scan | undefined = first; scan; scan = waiting.shift()) {
      const result = await this.ticketCheck.check(scan.code, scan.showId);
      if (waiting !== this.waiting) {
        return;
      }
      if (result === 'forbidden') {
        this.reset();
        await this.router.navigateByUrl('/forbidden', { skipLocationChange: true });
        return;
      }
      this.show(result);
    }
    this.busy.set(false);
  }

  private show(result: CheckInResult): void {
    const reading = { id: ++this.lastId, result };
    this.shown.update((before) => (this.startsAgain ? [reading] : [reading, ...before]));
    this.startsAgain = false;
  }
}
