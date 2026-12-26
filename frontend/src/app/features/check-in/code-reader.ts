import { inject, Injectable, OnDestroy, signal } from '@angular/core';
import { Router } from '@angular/router';
import { CheckInResult, TicketCheck } from './ticket-check';

/** Far more than anyone reads while one answer arrives. */
export const MAX_WAITING = 20;

interface Reading {
  readonly id: number;
  readonly result: CheckInResult;
}

/** Checks the codes one by one, in the order in which they were read. */
@Injectable()
export class CodeReader implements OnDestroy {
  private readonly ticketCheck = inject(TicketCheck);
  private readonly router = inject(Router);

  private readonly waiting: string[] = [];
  private readonly shown = signal<readonly Reading[]>([]);
  private readonly busy = signal(false);
  private startsAgain = true;
  private lastId = 0;

  /**
   * The last result first. Codes read without waiting for the answer keep all their results on the
   * page: otherwise a rejection could disappear behind the next person before anyone sees it.
   */
  readonly readings = this.shown.asReadonly();
  readonly checking = this.busy.asReadonly();

  read(code: string, showId: string): void {
    if (!this.busy()) {
      this.startsAgain = true;
      void this.checkAll(code, showId);
    } else if (this.waiting.length < MAX_WAITING) {
      this.waiting.push(code);
    } else {
      this.show({ kind: 'unknown' });
    }
  }

  /** Nobody would see the results of the codes that are still waiting. */
  ngOnDestroy(): void {
    this.waiting.length = 0;
  }

  private async checkAll(first: string, showId: string): Promise<void> {
    this.busy.set(true);
    try {
      for (let code: string | undefined = first; code; code = this.waiting.shift()) {
        const result = await this.ticketCheck.check(code, showId);
        if (result === 'forbidden') {
          this.waiting.length = 0;
          await this.router.navigateByUrl('/forbidden', { skipLocationChange: true });
          return;
        }
        this.show(result);
      }
    } finally {
      this.busy.set(false);
    }
  }

  private show(result: CheckInResult): void {
    const reading = { id: ++this.lastId, result };
    this.shown.update((before) => (this.startsAgain ? [reading] : [reading, ...before]));
    this.startsAgain = false;
  }
}
