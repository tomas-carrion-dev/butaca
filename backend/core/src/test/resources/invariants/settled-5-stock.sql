-- Invariant 5: the only places that are not for sale are the ones of the completed orders and of the holds
-- that nobody paid and are still in time. It does not trust the status of a hold with an order
SELECT s.id AS section_id, s.numbered, t.places AS taken, e.places AS should_be_taken
FROM booking.section s
CROSS JOIN LATERAL (
  SELECT s.held + s.sold + count(*) AS places
  FROM booking.seat
  WHERE section_id = s.id AND hold_id IS NOT NULL
) t
CROSS JOIN LATERAL (
  SELECT coalesce(sum(h.quantity), 0) AS places
  FROM booking.seat_hold h
  LEFT JOIN booking.order_process o ON o.hold_id = h.id
  WHERE h.section_id = s.id
    AND (o.status = 'COMPLETED' OR (o.id IS NULL AND h.status = 'ACTIVE' AND h.expires_at > now()))
) e
WHERE s.show_id = ANY(:shows)
  AND t.places <> e.places
