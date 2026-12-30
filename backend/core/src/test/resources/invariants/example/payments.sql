-- 61 pays 41, and so on
INSERT INTO payments.payment (id, order_id, show_id, amount_minor_units, currency, status, authorization_id,
                              correlation_id)
SELECT CAST('00000000-0000-0000-0000-0000000000' || id AS UUID),
       CAST('00000000-0000-0000-0000-0000000000' || order_id AS UUID),
       '00000000-0000-0000-0000-000000000001', amount, 'EUR', status, gen_random_uuid(), gen_random_uuid()
FROM (VALUES (61, 41, 9000, 'CAPTURED'),
             (62, 42, 9000, 'CAPTURED'),
             (63, 43, 4500, 'DECLINED'),
             (64, 44, 4500, 'REFUNDED'),
             (65, 45, 4500, 'VOIDED')) AS p (id, order_id, amount, status);

INSERT INTO payments.attempt (payment_id, operation, status, next_check_at)
SELECT CAST('00000000-0000-0000-0000-0000000000' || payment AS UUID), operation, status, now()
FROM (VALUES (61, 'AUTHORIZE', 'APPROVED'), (61, 'CAPTURE', 'APPROVED'),
             (62, 'AUTHORIZE', 'APPROVED'), (62, 'CAPTURE', 'APPROVED'),
             (63, 'AUTHORIZE', 'DECLINED'),
             (64, 'AUTHORIZE', 'APPROVED'), (64, 'CAPTURE', 'APPROVED'), (64, 'REFUND', 'APPROVED'),
             (65, 'AUTHORIZE', 'APPROVED'), (65, 'VOID', 'APPROVED')) AS a (payment, operation, status);
