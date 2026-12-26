import { Component, computed, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import type { Failure } from '../../core/api/failures';
import { SignedOut } from '../../core/auth/signed-out';
import { StepFocus } from '../../shared/step-focus/step-focus';

const HEADINGS = {
  show: { missing: 'We could not find this show', failed: 'This show did not load' },
  hold: { missing: 'We could not find these places', failed: 'Your places did not load' },
  order: { missing: 'We could not find this purchase', failed: 'Your purchase did not load' },
};

/** What takes the place of a whole step when it cannot be shown. */
@Component({
  selector: 'butaca-step-failure',
  imports: [LoadFailure, RouterLink, SignedOut, StepFocus],
  styleUrl: './step.css',
  template: `
    @switch (failure()) {
      @case ('signed-out') {
        <h1 butacaStepFocus>Your session ended</h1>
        <butaca-signed-out />
      }
      @case ('not-found') {
        <h1 butacaStepFocus>{{ headings().missing }}</h1>
        @if (subject() !== 'show') {
          <p>It does not exist, or it belongs to another account.</p>
        }
        <p><a routerLink="/">See all the shows</a></p>
      }
      @default {
        <h1 butacaStepFocus>{{ headings().failed }}</h1>
        <butaca-load-failure [retrying]="retrying()" (retry)="retry.emit()">
          It can be your connection or our server.
        </butaca-load-failure>
      }
    }
  `,
})
export class StepFailure {
  readonly subject = input.required<keyof typeof HEADINGS>();
  readonly failure = input.required<Failure>();
  readonly retrying = input(false);
  readonly retry = output();

  protected readonly headings = computed(() => HEADINGS[this.subject()]);
}
