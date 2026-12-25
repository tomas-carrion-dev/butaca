import { Component, input, output } from '@angular/core';
import { Button } from '../../shared/button/button';
import { Message } from '../../shared/message/message';

/** What could not be loaded, and a way to ask again. */
@Component({
  selector: 'butaca-load-failure',
  imports: [Button, Message],
  styleUrl: './load-failure.css',
  template: `
    <!-- It leaves while trying again, so a second failure is announced too -->
    @if (!retrying()) {
      <butaca-message kind="error"><ng-content /></butaca-message>
    }
    <button
      type="button"
      butacaButton
      variant="quiet"
      [sending]="retrying()"
      (click)="retry.emit()"
    >
      {{ retrying() ? 'Trying again' : 'Try again' }}
    </button>
  `,
})
export class LoadFailure {
  readonly retrying = input.required<boolean>();
  readonly retry = output();
}
