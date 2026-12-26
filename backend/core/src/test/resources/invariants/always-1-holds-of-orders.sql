-- Invariant 1: the places of an order are locked until it is charged, sold until the money is back, and then free.
-- The order and its hold change in one transaction. A status that is not here is wrong too
SELECT o.id AS order_id, o.status, h.id AS hold_id, h.status AS hold_status
FROM booking.order_process o
JOIN booking.seat_hold h ON h.id = o.hold_id
JOIN booking.section s ON s.id = h.section_id
WHERE s.show_id = ANY(:shows)
  AND h.status IS DISTINCT FROM CASE
    WHEN o.status IN ('AUTHORIZING', 'CAPTURING', 'VOIDING') THEN 'LOCKED'
    WHEN o.status IN ('ISSUING', 'REFUNDING', 'COMPLETED') THEN 'SOLD'
    WHEN o.status IN ('CANCELLED', 'REFUNDED') THEN 'RELEASED' END
