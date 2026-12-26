-- Invariant 2: an order has at most one payment, and that payment at most one approved charge
SELECT p.order_id, count(DISTINCT p.id) AS payments,
       count(a.id) FILTER (WHERE a.operation = 'CAPTURE' AND a.status = 'APPROVED') AS charges
FROM payments.payment p
LEFT JOIN payments.attempt a ON a.payment_id = p.id
WHERE p.show_id = ANY(:shows)
GROUP BY p.order_id
HAVING count(DISTINCT p.id) > 1
  OR count(a.id) FILTER (WHERE a.operation = 'CAPTURE' AND a.status = 'APPROVED') > 1
