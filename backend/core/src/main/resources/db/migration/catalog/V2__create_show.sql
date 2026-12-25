-- For the search: with trigrams, an index finds a text in the middle of another
CREATE EXTENSION pg_trgm SCHEMA catalog;

CREATE TABLE catalog.show
(
  id                       UUID        NOT NULL,
  organizer_id             UUID        NOT NULL,
  title                    TEXT        NOT NULL,
  venue                    TEXT        NOT NULL,
  -- The title and the venue, in lower case and without accents
  search_text              TEXT        NOT NULL,
  starts_at                TIMESTAMPTZ NOT NULL,
  currency                 TEXT        NOT NULL,
  -- Copied from the sections, which never change, so that the list reads one table
  lowest_price_minor_units BIGINT      NOT NULL,
  sales_open_at            TIMESTAMPTZ NOT NULL,
  max_tickets_per_buyer    INTEGER     NOT NULL,
  policy_version           BIGINT      NOT NULL DEFAULT 1,
  -- Null while the show is a draft
  published_at             TIMESTAMPTZ,
  CONSTRAINT show_pkey PRIMARY KEY (id),
  CONSTRAINT show_lowest_price_positive CHECK (lowest_price_minor_units > 0),
  CONSTRAINT show_max_tickets_per_buyer_positive CHECK (max_tickets_per_buyer > 0),
  CONSTRAINT show_policy_version_positive CHECK (policy_version > 0),
  CONSTRAINT show_sales_open_before_start CHECK (sales_open_at < starts_at)
);
-- Both serve the public list, which never shows a draft
CREATE INDEX show_published_starts_at_id_idx ON catalog.show (starts_at, id) WHERE published_at IS NOT NULL;
CREATE INDEX show_published_search_text_idx ON catalog.show USING gin (search_text catalog.gin_trgm_ops)
  WHERE published_at IS NOT NULL;

CREATE TABLE catalog.section
(
  id                UUID    NOT NULL,
  show_id           UUID    NOT NULL,
  -- The place of the section in its show, from 1
  position          INTEGER NOT NULL,
  name              TEXT    NOT NULL,
  numbered          BOOLEAN NOT NULL,
  price_minor_units BIGINT  NOT NULL,
  capacity          INTEGER NOT NULL,
  CONSTRAINT section_pkey PRIMARY KEY (id),
  CONSTRAINT section_show_position_key UNIQUE (show_id, position),
  CONSTRAINT section_show_fkey FOREIGN KEY (show_id) REFERENCES catalog.show (id),
  CONSTRAINT section_position_positive CHECK (position > 0),
  CONSTRAINT section_price_positive CHECK (price_minor_units > 0),
  CONSTRAINT section_capacity_positive CHECK (capacity > 0)
);

-- The number of a seat is its place in seat_ids, from 1. Two seats of a section cannot share their
-- row and number, because its rows have different labels
CREATE TABLE catalog.seat_row
(
  section_id UUID    NOT NULL,
  -- The place of the row in its section, from 1
  position   INTEGER NOT NULL,
  label      TEXT    NOT NULL,
  seat_ids   UUID[]  NOT NULL,
  CONSTRAINT seat_row_pkey PRIMARY KEY (section_id, position),
  CONSTRAINT seat_row_section_label_key UNIQUE (section_id, label),
  CONSTRAINT seat_row_section_fkey FOREIGN KEY (section_id) REFERENCES catalog.section (id),
  CONSTRAINT seat_row_position_positive CHECK (position > 0),
  CONSTRAINT seat_row_has_seats CHECK (cardinality(seat_ids) > 0)
);
