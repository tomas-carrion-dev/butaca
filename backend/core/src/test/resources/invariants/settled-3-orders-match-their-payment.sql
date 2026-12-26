-- Invariant 3: every order reached a final state, and it is the one of its payment
SELECT o.id AS order_id, o.status, o.failure_reason, p.status AS payment
FROM booking.order_process o
JOIN booking.seat_hold h ON h.id = o.hold_id
JOIN booking.section s ON s.id = h.section_id
LEFT JOIN payments.payment p ON p.order_id = o.id
WHERE s.show_id = ANY(:shows)
  AND p.status IS DISTINCT FROM CASE
    WHEN o.status = 'COMPLETED' THEN 'CAPTURED'
    WHEN o.status = 'REFUNDED' THEN 'REFUNDED'
    WHEN o.status = 'CANCELLED' THEN CASE o.failure_reason
      WHEN 'PAYMENT_DECLINED' THEN 'DECLINED'
      WHEN 'PAYMENT_UNAVAILABLE' THEN 'UNAVAILABLE'
      ELSE 'VOIDED' END
    ELSE 'none, because the order is not over' END
