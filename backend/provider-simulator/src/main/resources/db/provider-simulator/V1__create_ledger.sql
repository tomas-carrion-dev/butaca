-- "authorization" alone is a reserved word
CREATE TABLE payment_authorization
(
  id                 UUID   NOT NULL,
  reference          TEXT   NOT NULL,
  amount_minor_units BIGINT NOT NULL,
  currency           TEXT   NOT NULL,
  payment_token      TEXT   NOT NULL,
  CONSTRAINT payment_authorization_pkey PRIMARY KEY (id),
  CONSTRAINT payment_authorization_amount_positive CHECK (amount_minor_units > 0),
  CONSTRAINT payment_authorization_currency_code CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX payment_authorization_reference_idx ON payment_authorization (reference);

CREATE TABLE operation
(
  idempotency_key  UUID NOT NULL,
  id               UUID NOT NULL DEFAULT uuidv7(),
  type             TEXT NOT NULL,
  authorization_id UUID NOT NULL,
  status           TEXT NOT NULL,
  reason           TEXT,
  CONSTRAINT operation_pkey PRIMARY KEY (idempotency_key),
  CONSTRAINT operation_id UNIQUE (id),
  CONSTRAINT operation_authorization FOREIGN KEY (authorization_id) REFERENCES payment_authorization (id),
  CONSTRAINT operation_type_known CHECK (type IN ('AUTHORIZE', 'CAPTURE', 'VOID', 'REFUND')),
  CONSTRAINT operation_status_known CHECK (status IN ('APPROVED', 'DECLINED')),
  CONSTRAINT operation_reason_only_if_declined CHECK ((status = 'DECLINED') = (reason IS NOT NULL))
);
CREATE INDEX operation_authorization_id_idx ON operation (authorization_id);

CREATE TABLE ledger_entry
(
  -- The order of the entries. Those of one authorization are written one at a time
  id                 BIGINT GENERATED ALWAYS AS IDENTITY,
  operation_id       UUID   NOT NULL,
  authorization_id   UUID   NOT NULL,
  type               TEXT   NOT NULL,
  amount_minor_units BIGINT NOT NULL,
  CONSTRAINT ledger_entry_pkey PRIMARY KEY (id),
  CONSTRAINT ledger_entry_operation_once UNIQUE (operation_id),
  -- Whatever the code does, an authorization is charged at most once
  CONSTRAINT ledger_entry_type_once UNIQUE (authorization_id, type),
  CONSTRAINT ledger_entry_operation FOREIGN KEY (operation_id) REFERENCES operation (id),
  CONSTRAINT ledger_entry_authorization FOREIGN KEY (authorization_id) REFERENCES payment_authorization (id),
  CONSTRAINT ledger_entry_type_known CHECK (type IN ('HOLD', 'CHARGE', 'RELEASE', 'REFUND')),
  CONSTRAINT ledger_entry_amount_positive CHECK (amount_minor_units > 0)
);
-- A hold ends once: with a charge or with a release
CREATE UNIQUE INDEX ledger_entry_hold_ends_once ON ledger_entry (authorization_id) WHERE type IN ('CHARGE', 'RELEASE');

-- Keys whose first request got no answer. The next one with the same key does
CREATE TABLE unanswered_key
(
  idempotency_key UUID NOT NULL,
  CONSTRAINT unanswered_key_pkey PRIMARY KEY (idempotency_key)
);
