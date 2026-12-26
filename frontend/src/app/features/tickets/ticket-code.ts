import { httpResource } from '@angular/common/http';
import { Component, computed, input, output, resource } from '@angular/core';
import type { CredentialDetails, TicketDetails } from '../../core/api/butaca-v1';
import { failureOf } from '../../core/api/failures';
import { SignedOut } from '../../core/auth/signed-out';
import { Button } from '../../shared/button/button';
import { LoadFailure } from '../../shared/load-failure/load-failure';
import { Message } from '../../shared/message/message';
import { drawQr } from './qr-drawing';

/** At the door, a lost connection has to be told soon. */
const TIMEOUT_MS = 10_000;

/**
 * The code that lets a person in. Whoever has it enters, so it lives only in this component, which
 * exists while the code is open. Never store it, log it or put it in an address or a name.
 */
@Component({
  selector: 'butaca-ticket-code',
  imports: [Button, LoadFailure, Message, SignedOut],
  styleUrl: './ticket-code.css',
  template: `
    @switch (failure()) {
      @case (undefined) {
        <div aria-live="polite">
          @if (drawing(); as drawing) {
            <svg
              role="img"
              shape-rendering="crispEdges"
              [attr.aria-label]="name()"
              [attr.viewBox]="drawing.viewBox"
            >
              <path [attr.d]="drawing.path" />
            </svg>
          } @else if (!drawingResource.error()) {
            <p>Loading the code</p>
          }
        </div>
        @if (drawingResource.error()) {
          <butaca-load-failure
            [retrying]="drawingResource.isLoading()"
            (retry)="drawingResource.reload()"
          >
            We could not draw the code. The door also accepts it as text.
          </butaca-load-failure>
        }
        @if (content(); as content) {
          <details>
            <summary>Code as text</summary>
            <p class="content" translate="no">{{ content }}</p>
          </details>
        }
      }
      @case ('signed-out') {
        <p role="alert">Your session ended.</p>
        <butaca-signed-out />
      }
      @case ('not-found') {
        <butaca-message kind="error">This ticket is no longer in your account.</butaca-message>
        <button type="button" butacaButton (click)="outdated.emit()">Load the list again</button>
      }
      @default {
        <butaca-load-failure [retrying]="credential.isLoading()" (retry)="credential.reload()">
          We could not load the code. It can be your connection or our server.
        </butaca-load-failure>
      }
    }
  `,
})
export class TicketCode {
  readonly ticket = input.required<TicketDetails>();
  readonly outdated = output();

  protected readonly credential = httpResource<CredentialDetails>(() => ({
    url: `/api/v1/tickets/${encodeURIComponent(this.ticket().ticketId)}/credential`,
    timeout: TIMEOUT_MS,
  }));
  protected readonly failure = computed(() => failureOf(this.credential.error()));
  protected readonly content = computed(() =>
    this.credential.hasValue() ? this.credential.value().content : undefined,
  );

  protected readonly drawingResource = resource({
    params: () => this.content(),
    loader: ({ params }) => drawQr(params),
  });
  protected readonly drawing = computed(() =>
    this.drawingResource.hasValue() ? this.drawingResource.value() : undefined,
  );

  protected readonly name = computed(() => {
    const { attendeeName, seat, sectionName } = this.ticket();
    const place = seat ? `row ${seat.row}, seat ${seat.number}` : `standing in ${sectionName}`;
    return `QR code of ${attendeeName}, ${place}`;
  });
}
