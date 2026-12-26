CREATE TABLE payments.payment
(
  id                 UUID    NOT NULL DEFAULT uuidv7(),
  order_id           UUID    NOT NULL,
  show_id            UUID    NOT NULL,
  -- Null when the order was voided before its authorization arrived
  amount_minor_units BIGINT,
  currency           CHAR(3),
  status             TEXT    NOT NULL,
  -- The one of the provider. Capture, void and refund need it
  authorization_id   UUID,
  correlation_id     UUID    NOT NULL,
  CONSTRAINT payment_pkey PRIMARY KEY (id),
  CONSTRAINT payment_order UNIQUE (order_id),
  CONSTRAINT payment_amount_not_negative CHECK (amount_minor_units >= 0),
  CONSTRAINT payment_amount_known CHECK (
    num_nulls(amount_minor_units, currency) = 0
    OR (num_nulls(amount_minor_units, currency) = 2 AND status = 'VOIDED')),
  CONSTRAINT payment_status_known CHECK (status IN (
    'AUTHORIZING', 'VOID_REQUESTED', 'AUTHORIZED', 'DECLINED', 'UNAVAILABLE', 'CAPTURING', 'CAPTURED',
    'CAPTURE_FAILED', 'VOIDING', 'VOIDED', 'REFUNDING', 'REFUNDED')),
  CONSTRAINT payment_authorization_known CHECK (
    authorization_id IS NOT NULL
    OR status IN ('AUTHORIZING', 'VOID_REQUESTED', 'DECLINED', 'UNAVAILABLE', 'VOIDED'))
);

CREATE TABLE payments.attempt
(
  -- Also the idempotency key of the provider, so a repeated request never has another one
  id            UUID        NOT NULL DEFAULT uuidv7(),
  payment_id    UUID        NOT NULL,
  operation     TEXT        NOT NULL,
  status        TEXT        NOT NULL,
  requested_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  next_check_at TIMESTAMPTZ NOT NULL,
  alerted_at    TIMESTAMPTZ,
  CONSTRAINT attempt_pkey PRIMARY KEY (id),
  CONSTRAINT attempt_payment FOREIGN KEY (payment_id) REFERENCES payments.payment (id),
  -- Its index also serves the foreign key
  CONSTRAINT attempt_payment_operation UNIQUE (payment_id, operation),
  CONSTRAINT attempt_operation_known CHECK (operation IN ('AUTHORIZE', 'CAPTURE', 'VOID', 'REFUND')),
  CONSTRAINT attempt_status_known CHECK (
    status IN ('REQUESTED', 'UNKNOWN', 'APPROVED', 'DECLINED', 'NOT_PROCESSED'))
);
-- Only the unresolved ones, which are few. The reconciliation reads the oldest check first
CREATE INDEX attempt_unresolved_next_check_at_idx ON payments.attempt (next_check_at)
  WHERE status IN ('REQUESTED', 'UNKNOWN');
