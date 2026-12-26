import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import type {
  CheckInDetails,
  CheckInRequest,
  CredentialInvalidProblem,
  TicketAlreadyUsedProblem,
  WrongShowProblem,
} from '../../core/api/butaca-v1';
import { Device } from './device';

/** With people waiting, it is better to read again than to wait longer. */
export const ANSWER_TIMEOUT_MS = 10_000;

export type CheckInResult =
  | { readonly kind: 'accepted'; readonly checkIn: CheckInDetails }
  | { readonly kind: 'used-elsewhere' | 'used-here'; readonly at: string }
  | { readonly kind: 'wrong-show' | 'not-valid' | 'unknown' | 'logged-out' };

type Problem = TicketAlreadyUsedProblem | WrongShowProblem | CredentialInvalidProblem;

/** Asks the API whether a code lets its owner enter. */
@Injectable({ providedIn: 'root' })
export class TicketCheck {
  private readonly http = inject(HttpClient);
  private readonly device = inject(Device);

  async check(credential: string, showId: string): Promise<CheckInResult | 'forbidden'> {
    const request: CheckInRequest = { credential, showId, deviceId: this.device.id };
    try {
      const checkIn = await firstValueFrom(
        this.http.post<CheckInDetails>('/api/v1/check-ins', request, {
          timeout: ANSWER_TIMEOUT_MS,
        }),
      );
      return { kind: 'accepted', checkIn };
    } catch (error) {
      // HttpClient has no other kind of error
      return reasonOf(error as HttpErrorResponse);
    }
  }
}

function reasonOf(error: HttpErrorResponse): CheckInResult | 'forbidden' {
  if (error.status === 401) {
    return { kind: 'logged-out' };
  }
  if (error.status === 403) {
    return 'forbidden';
  }
  const problem = error.error as Problem | null;
  switch (problem?.type) {
    case '/problems/ticket-already-used':
      return {
        kind: problem.sameDevice ? 'used-here' : 'used-elsewhere',
        at: problem.firstCheckInAt,
      };
    case '/problems/wrong-show':
      return { kind: 'wrong-show' };
    case '/problems/credential-invalid':
      return { kind: 'not-valid' };
    default:
      // No clear answer. The person may have been let in already, so it is not a rejection
      return { kind: 'unknown' };
  }
}
