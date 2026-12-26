-- Invariant 1: an active, locked or sold hold has as many seats as its quantity says, and none in general
-- admission
SELECT h.id AS hold_id, h.status, s.numbered, h.quantity, a.seats
FROM booking.seat_hold h
JOIN booking.section s ON s.id = h.section_id
CROSS JOIN LATERAL (SELECT count(*) AS seats FROM booking.held_seat WHERE hold_id = h.id) a
WHERE s.show_id = ANY(:shows)
  AND h.status IN ('ACTIVE', 'LOCKED', 'SOLD')
  AND a.seats <> CASE WHEN s.numbered THEN h.quantity ELSE 0 END
