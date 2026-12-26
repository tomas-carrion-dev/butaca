import { min, required, SchemaFn, validate, validateHttp } from '@angular/forms/signals';
import type { AllowanceDetails } from '../../core/api/butaca-v1';
import { TIMEOUT_MS } from './purchases';

/** The buyer cannot get any more tickets, whatever the number is. */
export const NONE_LEFT = 'none-left';

/** Both the field and the rejection of the server say the limit with the same words. */
export function limitError({ maxTicketsPerBuyer: max, remaining }: AllowanceDetails) {
  const choose = remaining === 1 ? 'Choose 1.' : `Choose ${remaining} or fewer.`;
  return {
    kind: remaining > 0 ? 'limit' : NONE_LEFT,
    message:
      remaining === max
        ? `Each buyer can have ${max} tickets for this show. ${choose}`
        : `You already have ${max - remaining} of the ${max} tickets that each buyer can have. ${choose}`,
  };
}

/** They only help while choosing. The server checks the number again. */
export function quantityRules(showId: () => string): SchemaFn<{ quantity: number | null }> {
  const message = 'Enter a whole number, from 1.';
  return (path) => {
    required(path.quantity, { message });
    min(path.quantity, 1, { message });
    validate(path.quantity, ({ value }) =>
      Number.isInteger(value() ?? 1) ? undefined : { kind: 'whole', message },
    );
    validateHttp(path.quantity, {
      request: () => ({
        url: `/api/v1/shows/${encodeURIComponent(showId())}/allowance`,
        timeout: TIMEOUT_MS,
      }),
      onSuccess: (allowance: AllowanceDetails, { value }) =>
        (value() ?? 0) > allowance.remaining ? limitError(allowance) : undefined,
      // Not knowing the limit is not a reason to stop: the server decides
      onError: () => undefined,
    });
  };
}
