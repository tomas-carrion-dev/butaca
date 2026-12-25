-- Nobody reads the title, the venue and the names yet. OrderConfirmed will need them, they only come
-- in ShowPublished, and that message is not repeated: a show saved without them would never get them.
-- Without a default, because no version has been released and there are no rows to fill
ALTER TABLE booking.show
  ADD COLUMN title TEXT NOT NULL,
  ADD COLUMN venue TEXT NOT NULL;
ALTER TABLE booking.section ADD COLUMN name TEXT NOT NULL;

-- The inventory of the numbered sections: a seat is taken while it has a hold. These sections leave
-- section.held at 0. With a counter, the buyers of different seats would all wait for the same row
CREATE TABLE booking.seat
(
  id         UUID    NOT NULL,
  section_id UUID    NOT NULL,
  row_label  TEXT    NOT NULL,
  number     INTEGER NOT NULL,
  hold_id    UUID,
  CONSTRAINT seat_pkey PRIMARY KEY (id),
  CONSTRAINT seat_section_row_number_key UNIQUE (section_id, row_label, number),
  CONSTRAINT seat_section_fkey FOREIGN KEY (section_id) REFERENCES booking.section (id),
  CONSTRAINT seat_hold_fkey FOREIGN KEY (hold_id) REFERENCES booking.seat_hold (id),
  CONSTRAINT seat_number_positive CHECK (number > 0)
);
-- For the availability, which lists the taken seats of a section in order. With the id, it can be read
-- from the index alone
CREATE INDEX seat_taken_section_id_idx ON booking.seat (section_id, id) WHERE hold_id IS NOT NULL;
-- For the end of a hold, which returns its seats
CREATE INDEX seat_taken_hold_id_idx ON booking.seat (hold_id) WHERE hold_id IS NOT NULL;

-- What each hold asked for. It stays when the hold ends, to show it and to recognise a repeated request
CREATE TABLE booking.held_seat
(
  hold_id UUID NOT NULL,
  seat_id UUID NOT NULL,
  CONSTRAINT held_seat_pkey PRIMARY KEY (hold_id, seat_id),
  CONSTRAINT held_seat_hold_fkey FOREIGN KEY (hold_id) REFERENCES booking.seat_hold (id),
  CONSTRAINT held_seat_seat_fkey FOREIGN KEY (seat_id) REFERENCES booking.seat (id)
);
CREATE INDEX held_seat_seat_id_idx ON booking.held_seat (seat_id);
