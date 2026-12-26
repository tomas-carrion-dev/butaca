import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { SignedOut } from '../../core/auth/signed-out';
import { Message } from '../../shared/message/message';
import { ZonePipe } from '../../shared/zone/zone-pipe';
import type { Answer } from './answers';

/** Why nothing was held. The limit of the buyer and the lost seats are said where they are chosen. */
@Component({
  selector: 'butaca-hold-answer',
  imports: [DatePipe, Message, SignedOut, ZonePipe],
  styleUrl: './hold-answer.css',
  template: `
    @switch (answer()?.kind) {
      @case ('signed-out') {
        <butaca-message kind="error">Your session ended. <butaca-signed-out /></butaca-message>
      }
      @case ('not-found') {
        <butaca-message kind="error">This section is no longer on sale.</butaca-message>
      }
    }
    @if (problem(); as problem) {
      <butaca-message kind="error">
        @switch (problem.type) {
          @case ('/problems/not-enough-stock') {
            There are not enough places left. Choose fewer.
          }
          @case ('/problems/show-not-on-sale') {
            Sales are not open yet. Come back on
            {{ problem.salesOpenAt | date: 'EEEE d MMMM, HH:mm' }}
            {{ problem.salesOpenAt | butacaZone }}.
          }
          @case ('/problems/sales-closed') {
            Sales are closed because the show has started.
          }
          @case ('/problems/request-in-progress') {
            We are still working on your previous request. Wait a few seconds and try again.
          }
          @default {
            The places could not be held. Reload the page and choose again.
          }
        }
      </butaca-message>
    }
  `,
})
export class HoldAnswer {
  readonly answer = input.required<Answer<unknown> | undefined>();

  protected readonly problem = computed(() => {
    const answer = this.answer();
    const problem = answer?.kind === 'rejected' ? answer.problem : undefined;
    return problem?.type === '/problems/purchase-limit-exceeded' ||
      problem?.type === '/problems/seats-unavailable'
      ? undefined
      : problem;
  });
}
