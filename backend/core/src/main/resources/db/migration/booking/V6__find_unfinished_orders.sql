ALTER TABLE booking.order_process
  -- Since when the order is in its status. The orders from before start to count now
  ADD COLUMN status_since     TIMESTAMPTZ NOT NULL DEFAULT now(),
  -- When a person was told that it has been in this status for too long. Empty again after each change
  ADD COLUMN stuck_alerted_at TIMESTAMPTZ;

-- The orders that wait for an authorization, by the end of their time
CREATE INDEX order_process_authorizing_deadline_at_id_idx ON booking.order_process (deadline_at, id)
  WHERE status = 'AUTHORIZING';

-- The orders that someone else must move, until a person is told
CREATE INDEX order_process_waiting_status_since_idx ON booking.order_process (status_since)
  WHERE status IN ('CAPTURING', 'VOIDING', 'ISSUING', 'REFUNDING') AND stuck_alerted_at IS NULL;
