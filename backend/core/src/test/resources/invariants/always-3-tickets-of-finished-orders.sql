-- Invariant 3: a completed order has one ticket for each of its places, and no other finished order has any.
-- It starts from the orders, so it says nothing about tickets whose order is not in Booking
SELECT o.id AS order_id, o.status, h.quantity, t.tickets, t.for_its_places
FROM booking.order_process o
JOIN booking.seat_hold h ON h.id = o.hold_id
JOIN booking.section s ON s.id = h.section_id
CROSS JOIN LATERAL (
  SELECT count(*) AS tickets,
         count(*) FILTER (WHERE CASE
           WHEN s.numbered
             THEN EXISTS (SELECT FROM booking.held_seat WHERE hold_id = h.id AND seat_id = i.seat_id)
           ELSE i.seat_id IS NULL END) AS for_its_places
  FROM ticketing.ticket i
  WHERE i.order_id = o.id
) t
WHERE s.show_id = ANY(:shows)
  AND CASE
    WHEN o.status = 'COMPLETED' THEN t.tickets <> h.quantity OR t.for_its_places <> h.quantity
    WHEN o.status IN ('CANCELLED', 'REFUNDED') THEN t.tickets > 0
    ELSE false END
