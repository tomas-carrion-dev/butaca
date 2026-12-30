-- Of Payments: the payments of the shows, and the ones of these orders in any other show
SELECT p.order_id, p.show_id, p.status, p.amount_minor_units AS amount, p.currency,
       EXISTS (SELECT FROM payments.attempt
               WHERE payment_id = p.id AND operation = 'CAPTURE' AND status = 'APPROVED') AS charged
FROM payments.payment p
WHERE p.show_id = ANY(:shows) OR p.order_id = ANY(:orders)
