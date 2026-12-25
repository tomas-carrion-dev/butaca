CREATE TABLE booking.show
(
  id            UUID        NOT NULL,
  sales_open_at TIMESTAMPTZ NOT NULL,
  starts_at     TIMESTAMPTZ NOT NULL,
  CONSTRAINT show_pkey PRIMARY KEY (id)
);

CREATE TABLE booking.section
(
  id                UUID    NOT NULL,
  show_id           UUID    NOT NULL,
  numbered          BOOLEAN NOT NULL,
  price_minor_units BIGINT  NOT NULL,
  currency          CHAR(3) NOT NULL,
  capacity          INTEGER NOT NULL,
  held              INTEGER NOT NULL DEFAULT 0,
  sold              INTEGER NOT NULL DEFAULT 0,
  CONSTRAINT section_pkey PRIMARY KEY (id),
  CONSTRAINT section_show_fkey FOREIGN KEY (show_id) REFERENCES booking.show (id),
  CONSTRAINT section_price_not_negative CHECK (price_minor_units >= 0),
  CONSTRAINT section_held_not_negative CHECK (held >= 0),
  CONSTRAINT section_sold_not_negative CHECK (sold >= 0),
  -- The last line of defence of invariant 1. The conditional update is the first
  CONSTRAINT section_within_capacity CHECK (held + sold <= capacity)
);
CREATE INDEX section_show_id_idx ON booking.section (show_id);

CREATE TABLE booking.seat_hold
(
  id                     UUID        NOT NULL DEFAULT uuidv7(),
  buyer_id               UUID        NOT NULL,
  idempotency_key        UUID        NOT NULL,
  section_id             UUID        NOT NULL,
  quantity               INTEGER     NOT NULL,
  unit_price_minor_units BIGINT      NOT NULL,
  currency               CHAR(3)     NOT NULL,
  status                 TEXT        NOT NULL,
  expires_at             TIMESTAMPTZ NOT NULL,
  CONSTRAINT seat_hold_pkey PRIMARY KEY (id),
  CONSTRAINT seat_hold_idempotency_key UNIQUE (buyer_id, idempotency_key),
  CONSTRAINT seat_hold_section_fkey FOREIGN KEY (section_id) REFERENCES booking.section (id),
  CONSTRAINT seat_hold_quantity_positive CHECK (quantity > 0),
  CONSTRAINT seat_hold_price_not_negative CHECK (unit_price_minor_units >= 0),
  CONSTRAINT seat_hold_status_known CHECK (status IN ('ACTIVE', 'EXPIRED', 'RELEASED'))
);
CREATE INDEX seat_hold_section_id_idx ON booking.seat_hold (section_id);
-- Only what the expiry job looks for, so it stays small while the table grows
CREATE INDEX seat_hold_active_expires_at_idx ON booking.seat_hold (expires_at) WHERE status = 'ACTIVE';
