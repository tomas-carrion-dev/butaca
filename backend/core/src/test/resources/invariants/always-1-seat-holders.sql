-- Invariant 1: a seat is taken by the only active, locked or sold hold that includes it, which is of its
-- section. Without such a hold, it is free
SELECT s.id AS seat_id, s.section_id, s.hold_id AS taken_by, h.id AS should_be_taken_by,
       h.section_id AS section_of_the_hold
FROM booking.seat s
JOIN booking.section c ON c.id = s.section_id
LEFT JOIN (booking.held_seat a JOIN booking.seat_hold h
           ON h.id = a.hold_id AND h.status IN ('ACTIVE', 'LOCKED', 'SOLD'))
  ON a.seat_id = s.id
WHERE c.show_id = ANY(:shows)
  AND (s.hold_id IS DISTINCT FROM h.id OR h.section_id <> s.section_id)
