-- Invariant 8: what each buyer has in a show is the sum of their active, locked and sold holds, and never
-- exceeds the highest limit that the show had. The database only keeps the current limit, so the highest one
-- is a parameter. FULL JOIN: a buyer with holds and without a row of their own is wrong too
SELECT b.buyer_id, l.show_id, b.tickets, b.tickets_of_the_holds, l.highest_limit
FROM unnest(:shows, :limits) AS l (show_id, highest_limit)
CROSS JOIN LATERAL (
  SELECT buyer_id, coalesce(a.tickets, 0) AS tickets, coalesce(h.tickets, 0) AS tickets_of_the_holds
  FROM (SELECT buyer_id, tickets FROM booking.buyer_allowance WHERE show_id = l.show_id) a
  FULL JOIN (
    SELECT h.buyer_id, sum(h.quantity) AS tickets
    FROM booking.seat_hold h
    JOIN booking.section s ON s.id = h.section_id
    WHERE s.show_id = l.show_id AND h.status IN ('ACTIVE', 'LOCKED', 'SOLD')
    GROUP BY h.buyer_id
  ) h USING (buyer_id)
) b
WHERE b.tickets <> b.tickets_of_the_holds
  OR greatest(b.tickets, b.tickets_of_the_holds) > l.highest_limit
