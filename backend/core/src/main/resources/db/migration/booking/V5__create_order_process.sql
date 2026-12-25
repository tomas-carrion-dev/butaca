-- LOCKED while its order is in progress, and SOLD once the buyer paid. Neither expires
ALTER TABLE booking.seat_hold
  DROP CONSTRAINT seat_hold_status_known,
  ADD CONSTRAINT seat_hold_status_known CHECK (status IN ('ACTIVE', 'LOCKED', 'SOLD', 'EXPIRED', 'RELEASED'));

-- The show, the section, the quantity and the price are the ones of the hold, which never change
CREATE TABLE booking.order_process
(
  id              UUID        NOT NULL DEFAULT uuidv7(),
  hold_id         UUID        NOT NULL,
  buyer_id        UUID        NOT NULL,
  idempotency_key UUID        NOT NULL,
  -- SHA-256 in hexadecimal. It recognises a repeated request without keeping the payment token
  request_hash    TEXT        NOT NULL,
  status          TEXT        NOT NULL,
  failure_reason  TEXT,
  -- Grows with every change of the status, so two messages never change the same one
  version         INTEGER     NOT NULL DEFAULT 0,
  -- When the order stops waiting for the authorization
  deadline_at     TIMESTAMPTZ NOT NULL,
  -- Goes in every message of this purchase
  correlation_id  UUID        NOT NULL DEFAULT uuidv7(),
  created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT order_process_pkey PRIMARY KEY (id),
  CONSTRAINT order_process_hold_key UNIQUE (hold_id),
  CONSTRAINT order_process_idempotency_key UNIQUE (buyer_id, idempotency_key),
  CONSTRAINT order_process_hold_fkey FOREIGN KEY (hold_id) REFERENCES booking.seat_hold (id),
  CONSTRAINT order_process_status_known CHECK (status IN (
    'AUTHORIZING', 'CAPTURING', 'ISSUING', 'COMPLETED', 'VOIDING', 'CANCELLED', 'REFUNDING', 'REFUNDED')),
  -- An order that ends badly always says why. Without the coalesce, a missing reason would be accepted,
  -- because a CHECK only rejects what is false
  CONSTRAINT order_process_reason_matches_status CHECK (CASE
    WHEN status = 'VOIDING'
      THEN coalesce(failure_reason IN ('DEADLINE_PASSED', 'CAPTURE_FAILED'), false)
    WHEN status = 'CANCELLED'
      THEN coalesce(failure_reason IN
        ('PAYMENT_DECLINED', 'PAYMENT_UNAVAILABLE', 'DEADLINE_PASSED', 'CAPTURE_FAILED'), false)
    WHEN status IN ('REFUNDING', 'REFUNDED')
      THEN coalesce(failure_reason = 'TICKETS_NOT_ISSUED', false)
    ELSE failure_reason IS NULL END)
);

-- The list of a buyer, newest first
CREATE INDEX order_process_buyer_id_id_idx ON booking.order_process (buyer_id, id);

CREATE TABLE booking.attendee
(
  order_id UUID    NOT NULL,
  -- From 1, in the order of the seats of the hold
  position INTEGER NOT NULL,
  -- Personal data
  name     TEXT    NOT NULL,
  CONSTRAINT attendee_pkey PRIMARY KEY (order_id, position),
  CONSTRAINT attendee_order_fkey FOREIGN KEY (order_id) REFERENCES booking.order_process (id),
  CONSTRAINT attendee_position_positive CHECK (position > 0)
);

-- Every message that an order received. The key makes a repeated one harmless
CREATE TABLE booking.order_message
(
  message_id  UUID        NOT NULL,
  order_id    UUID        NOT NULL,
  type        TEXT        NOT NULL,
  -- False if it was late or did not match the state, so it changed nothing
  applied     BOOLEAN     NOT NULL DEFAULT false,
  received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT order_message_pkey PRIMARY KEY (message_id),
  CONSTRAINT order_message_order_fkey FOREIGN KEY (order_id) REFERENCES booking.order_process (id)
);

CREATE INDEX order_message_order_id_idx ON booking.order_message (order_id);
