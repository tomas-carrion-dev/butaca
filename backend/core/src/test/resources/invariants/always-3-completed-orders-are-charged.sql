-- Invariant 3: a completed order is charged
SELECT o.id AS order_id, p.status AS payment
FROM booking.order_process o
JOIN booking.seat_hold h ON h.id = o.hold_id
JOIN booking.section s ON s.id = h.section_id
LEFT JOIN payments.payment p ON p.order_id = o.id
WHERE s.show_id = ANY(:shows)
  AND o.status = 'COMPLETED'
  AND (p.status IS DISTINCT FROM 'CAPTURED'
    OR NOT EXISTS (SELECT FROM payments.attempt
                   WHERE payment_id = p.id AND operation = 'CAPTURE' AND status = 'APPROVED'))
