-- Invariant 1: the counters of a general admission section say what its holds say, and never exceed the
-- capacity. A numbered section leaves them at 0, because its seats decide
SELECT s.id AS section_id, s.numbered, s.capacity, s.held, s.sold,
       h.held AS held_by_its_holds, h.sold AS sold_by_its_holds
FROM booking.section s
CROSS JOIN LATERAL (
  SELECT coalesce(sum(quantity) FILTER (WHERE status IN ('ACTIVE', 'LOCKED')), 0) AS held,
         coalesce(sum(quantity) FILTER (WHERE status = 'SOLD'), 0) AS sold
  FROM booking.seat_hold
  WHERE section_id = s.id AND NOT s.numbered
) h
WHERE s.show_id = ANY(:shows)
  AND (s.held <> h.held OR s.sold <> h.sold OR s.held + s.sold > s.capacity)
