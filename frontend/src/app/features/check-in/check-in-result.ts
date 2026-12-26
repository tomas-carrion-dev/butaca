import { DatePipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';
import { Button } from '../../shared/button/button';
import { ZonePipe } from '../../shared/zone/zone-pipe';
import { CheckInResult as Result } from './ticket-check';

interface Look {
  readonly word: string;
  /** A shape of its own, so nobody needs the colour. */
  readonly mark: string;
}

const LOOKS: Record<Result['kind'], Look> = {
  accepted: { word: 'Let them in', mark: 'm7 17-7-7 2.5-2.5L7 12 17.5 2 20 4.5Z' },
  'used-elsewhere': {
    word: 'Already used',
    mark: 'M10 0a10 10 0 1 0 0 20 10 10 0 0 0 0-20ZM4 8h12v4H4Z',
  },
  'used-here': { word: 'Already scanned here', mark: 'M0 0h13v4H4v9H0ZM7 7h13v13H7Z' },
  'wrong-show': { word: 'Another show', mark: 'm11 1 9 9-9 9-3-3 4-4H0V8h12L8 4Z' },
  'not-valid': {
    word: 'Not valid',
    mark: 'm3 0 7 7 7-7 3 3-7 7 7 7-3 3-7-7-7 7-3-3 7-7-7-7Z',
  },
  unknown: {
    word: 'We could not check it',
    mark: 'M3 7a7 7 0 1 1 9 6.7V14H8v-3c3 0 5-1.5 5-4a3 3 0 0 0-6 0ZM8 16h4v4H8Z',
  },
  'logged-out': { word: 'Log in again', mark: 'M10 1 20 19H0ZM9 7v6h2V7ZM9 14.5v2h2v-2Z' },
};

/** What to do with the person at the door, readable at arm's length. */
@Component({
  selector: 'butaca-check-in-result',
  imports: [Button, DatePipe, ZonePipe],
  styleUrl: './check-in-result.css',
  host: {
    '[attr.data-kind]': 'result().kind',
    // Without a role, an accepted ticket waits for its turn in the polite region of the page
    '[attr.role]': "result().kind === 'accepted' ? null : 'alert'",
  },
  template: `
    <h2>
      <svg viewBox="0 0 20 20" aria-hidden="true">
        <path fill-rule="evenodd" [attr.d]="look().mark" />
      </svg>
      <span>{{ look().word }}</span>
    </h2>
    @let current = result();
    @switch (current.kind) {
      @case ('accepted') {
        <p class="name">{{ current.checkIn.attendeeName }}</p>
        <p>
          {{ current.checkIn.sectionName }}<br />
          @if (current.checkIn.seat; as seat) {
            Row {{ seat.row }}, seat {{ seat.number }}
          } @else {
            Standing, no assigned place
          }
        </p>
      }
      @case ('used-elsewhere') {
        <p>
          Someone entered with this ticket at {{ current.at | date: 'HH:mm:ss' }}
          {{ current.at | butacaZone }}, on another device.
        </p>
      }
      @case ('used-here') {
        <p>
          This device let this ticket in at {{ current.at | date: 'HH:mm:ss' }}
          {{ current.at | butacaZone }}.
        </p>
      }
      @case ('wrong-show') {
        <p>This ticket is not for this show.</p>
      }
      @case ('not-valid') {
        <p>This code is not a Butaca ticket, or it was changed.</p>
      }
      @case ('unknown') {
        <p>We do not know if this ticket was let in. Read the code again.</p>
      }
      @case ('logged-out') {
        <p>Your session ended and this code was not checked. Log in and read it again.</p>
        <button type="button" butacaButton (click)="logIn.emit()">Log in</button>
      }
    }
  `,
})
export class CheckInResult {
  readonly result = input.required<Result>();
  readonly logIn = output();
  protected readonly look = computed(() => LOOKS[this.result().kind]);
}
