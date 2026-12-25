CREATE TABLE ticketing.ticket
(
  id                   UUID        NOT NULL DEFAULT uuidv7(),
  order_id             UUID        NOT NULL,
  -- The place of the ticket in its order, from 1. With the order, it says if a ticket was already issued
  position             INTEGER     NOT NULL,
  buyer_id             UUID        NOT NULL,
  show_id              UUID        NOT NULL,
  show_title           TEXT        NOT NULL,
  venue                TEXT        NOT NULL,
  show_starts_at       TIMESTAMPTZ NOT NULL,
  section_name         TEXT        NOT NULL,
  seat_id              UUID,
  seat_row             TEXT,
  seat_number          INTEGER,
  attendee_name        TEXT        NOT NULL,
  credential_version   INTEGER     NOT NULL DEFAULT 1,
  status               TEXT        NOT NULL,
  checked_in_at        TIMESTAMPTZ,
  checked_in_device_id UUID,
  CONSTRAINT ticket_pkey PRIMARY KEY (id),
  CONSTRAINT ticket_order_position UNIQUE (order_id, position),
  -- Tickets without a seat do not collide, because two nulls are never equal
  CONSTRAINT ticket_show_seat UNIQUE (show_id, seat_id),
  CONSTRAINT ticket_position_positive CHECK (position > 0),
  CONSTRAINT ticket_seat_complete CHECK (num_nulls(seat_id, seat_row, seat_number) IN (0, 3)),
  CONSTRAINT ticket_credential_version_positive CHECK (credential_version > 0),
  CONSTRAINT ticket_status_known CHECK (status IN ('VALID', 'USED')),
  CONSTRAINT ticket_check_in_only_if_used CHECK (
    num_nonnulls(checked_in_at, checked_in_device_id) = CASE status WHEN 'USED' THEN 2 ELSE 0 END)
);
-- The list of a buyer, newest first
CREATE INDEX ticket_buyer_id_id_idx ON ticketing.ticket (buyer_id, id);
