-- Invariant 5: an expired or released hold keeps no seats
SELECT h.id AS hold_id, h.status, t.id AS seat_id
FROM booking.seat t
JOIN booking.section s ON s.id = t.section_id
JOIN booking.seat_hold h ON h.id = t.hold_id
WHERE s.show_id = ANY(:shows)
  AND h.status IN ('EXPIRED', 'RELEASED')
