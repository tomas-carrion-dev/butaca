-- Invariant 3: a completed order is charged, for the price of its hold
SELECT o.id AS order_id, p.status AS payment, p.amount_minor_units, p.currency,
       h.quantity * h.unit_price_minor_units AS price, h.currency AS price_currency
FROM booking.order_process o
JOIN booking.seat_hold h ON h.id = o.hold_id
JOIN booking.section s ON s.id = h.section_id
LEFT JOIN payments.payment p ON p.order_id = o.id
WHERE s.show_id = ANY(:shows)
  AND o.status = 'COMPLETED'
  AND (p.status IS DISTINCT FROM 'CAPTURED'
    OR p.amount_minor_units IS DISTINCT FROM h.quantity * h.unit_price_minor_units
    OR p.currency IS DISTINCT FROM h.currency
    OR NOT EXISTS (SELECT FROM payments.attempt
                   WHERE payment_id = p.id AND operation = 'CAPTURE' AND status = 'APPROVED'))
