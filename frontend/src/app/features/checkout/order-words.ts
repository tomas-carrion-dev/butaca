import type { OrderDetails } from '../../core/api/butaca-v1';

export interface OrderWords {
  readonly heading: string;
  readonly detail?: string;
  /** What happened with the money, next to the amount. */
  readonly money: string;
}

const WORDS: Record<OrderDetails['status'], OrderWords> = {
  // Until the bank gives a definite answer, nothing says that the payment failed
  AUTHORIZING: confirming(),
  CAPTURING: confirming(),
  ISSUING: {
    heading: 'Paid. We are preparing your tickets',
    detail: 'The places are yours. You do not need to do anything else.',
    money: 'Paid',
  },
  COMPLETED: {
    heading: 'Your purchase is complete',
    money: 'Paid',
  },
  VOIDING: {
    heading: 'This purchase is not going ahead',
    detail: 'You will not be charged. We are closing it with the bank.',
    money: 'Not charged',
  },
  CANCELLED: {
    heading: 'This purchase was cancelled',
    detail: 'You were not charged, and the places are no longer yours.',
    money: 'Not charged',
  },
  REFUNDING: {
    heading: 'Your money is on its way back',
    detail: 'We are returning the full amount to your card.',
    money: 'Being returned',
  },
  REFUNDED: {
    heading: 'Your money was returned',
    detail: 'The full amount went back to your card.',
    money: 'Returned',
  },
};

function confirming(): OrderWords {
  return {
    heading: 'We are confirming your payment',
    detail: 'This page changes by itself when the bank answers.',
    money: 'Total',
  };
}

export function orderWords({ status, failureReason }: OrderDetails): OrderWords {
  const words = WORDS[status];
  const explained = status === 'CANCELLED' || status === 'REFUNDING' || status === 'REFUNDED';
  return explained && failureReason
    ? { ...words, detail: `${reasonOf(failureReason)} ${words.detail ?? ''}` }
    : words;
}

/** Without a `default`, so a new reason does not compile until it has its sentence. */
function reasonOf(reason: NonNullable<OrderDetails['failureReason']>): string {
  switch (reason) {
    case 'PAYMENT_DECLINED':
      return 'The bank declined the card.';
    case 'PAYMENT_UNAVAILABLE':
      return 'We could not reach the payment service.';
    case 'CAPTURE_FAILED':
      return 'The bank approved the card, but the charge did not go through.';
    case 'DEADLINE_PASSED':
      return 'The bank took too long to confirm the payment, so we stopped.';
    case 'TICKETS_NOT_ISSUED':
      return 'We could not issue your tickets.';
  }
}
