-- Invariant 5: no hold is still active after its time
SELECT h.id AS hold_id, h.expires_at
FROM booking.seat_hold h
JOIN booking.section s ON s.id = h.section_id
WHERE s.show_id = ANY(:shows)
  AND h.status = 'ACTIVE' AND h.expires_at <= now()
