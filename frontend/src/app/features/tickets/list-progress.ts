import { Component, computed, input } from '@angular/core';
import type { PagedList } from '../../core/api/paged-list';
import { SignedOut } from '../../core/auth/signed-out';
import { Button } from '../../shared/button/button';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { LoadingTickets } from '../../shared/loading-tickets/loading-tickets';
import { Message } from '../../shared/message/message';
import { StepFocus } from '../../shared/step-focus/step-focus';

/** What goes below the items of a list: the next page, or why something did not arrive. */
@Component({
  selector: 'butaca-list-progress',
  imports: [Button, LoadFailure, LoadingTickets, Message, SignedOut, StepFocus],
  styleUrl: './list-progress.css',
  template: `
    @if (list().failure() === 'signed-out') {
      <h2 butacaStepFocus>Your session ended</h2>
      <butaca-signed-out />
    } @else if (list().shown().nextCursor) {
      @if (list().failed() && !list().loading()) {
        <butaca-message kind="error">
          We could not load more {{ items() }}. It can be your connection or our server.
        </butaca-message>
      }
      <!-- One button for the three cases, so it keeps the focus -->
      <button
        type="button"
        butacaButton
        variant="quiet"
        [sending]="list().loading()"
        (click)="list().loadMore()"
      >
        {{ moreLabel() }}
      </button>
    } @else if (list().failed()) {
      <butaca-load-failure [retrying]="list().loading()" (retry)="list().loadMore()">
        We could not load your {{ items() }}. It can be your connection or our server.
      </butaca-load-failure>
    } @else if (list().loading()) {
      <butaca-loading-tickets />
    }
  `,
})
export class ListProgress {
  readonly list = input.required<PagedList<unknown>>();
  /** What the list has, in plural. */
  readonly items = input.required<string>();

  protected readonly moreLabel = computed(() => {
    if (this.list().loading()) {
      return `Loading more ${this.items()}`;
    }
    return this.list().failed() ? 'Try again' : `Show more ${this.items()}`;
  });
}
