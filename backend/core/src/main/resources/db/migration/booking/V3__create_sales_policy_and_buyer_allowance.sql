-- Without a foreign key to booking.show: messages have no guaranteed order, so a change of the policy
-- can arrive before its show. Rejecting it would lose the change
CREATE TABLE booking.sales_policy
(
  show_id               UUID        NOT NULL,
  version               BIGINT      NOT NULL,
  sales_open_at         TIMESTAMPTZ NOT NULL,
  max_tickets_per_buyer INTEGER     NOT NULL,
  CONSTRAINT sales_policy_pkey PRIMARY KEY (show_id),
  CONSTRAINT sales_policy_limit_positive CHECK (max_tickets_per_buyer > 0)
);

-- The opening is part of the policy, and changes with it
ALTER TABLE booking.show DROP COLUMN sales_open_at;

-- Without a foreign key to booking.show: a row is only written after its hold, and the section of the
-- hold already has that key. Another one would need an index and a check in the busiest path
CREATE TABLE booking.buyer_allowance
(
  buyer_id UUID    NOT NULL,
  show_id  UUID    NOT NULL,
  tickets  INTEGER NOT NULL,
  CONSTRAINT buyer_allowance_pkey PRIMARY KEY (buyer_id, show_id),
  CONSTRAINT buyer_allowance_tickets_not_negative CHECK (tickets >= 0)
);
