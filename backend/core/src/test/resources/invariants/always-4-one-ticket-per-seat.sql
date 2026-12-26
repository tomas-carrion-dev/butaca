-- Invariant 4: two tickets of the same seat would let two people in
SELECT seat_id, count(*) AS tickets, array_agg(order_id) AS orders
FROM ticketing.ticket
WHERE show_id = ANY(:shows) AND seat_id IS NOT NULL
GROUP BY seat_id
HAVING count(*) > 1
