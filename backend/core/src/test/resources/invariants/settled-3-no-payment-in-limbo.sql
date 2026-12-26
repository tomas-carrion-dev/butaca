-- Invariant 3: no authorization is left without a charge or a release, and no request without its result
SELECT p.order_id, p.status AS payment, a.operation, a.status AS attempt, a.requested_at
FROM payments.payment p
LEFT JOIN payments.attempt a ON a.payment_id = p.id AND a.status IN ('REQUESTED', 'UNKNOWN')
WHERE p.show_id = ANY(:shows)
  AND (a.id IS NOT NULL OR p.status NOT IN ('DECLINED', 'UNAVAILABLE', 'CAPTURED', 'VOIDED', 'REFUNDED'))
