-- A show with every kind of end, and nothing wrong, in the database of each module. The tests of the rules
-- damage it, and undo it later
INSERT INTO booking.show (id, title, venue, starts_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'Example Show', 'Example Venue', now() + INTERVAL '1 day');

INSERT INTO booking.sales_policy (show_id, version, sales_open_at, max_tickets_per_buyer)
VALUES ('00000000-0000-0000-0000-000000000001', 1, now() - INTERVAL '1 day', 4);

-- 11 is general admission and 12 has seats
INSERT INTO booking.section (id, show_id, name, numbered, price_minor_units, currency, capacity, held, sold)
VALUES ('00000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000001', 'Floor', false, 4500, 'EUR', 10, 1, 2),
       ('00000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000001', 'Stalls', true, 4500, 'EUR', 4, 0, 0);

-- 31 and 32 are sold, 33 is still in time, 34 was refunded, 35 expired, and 36 and 37 were cancelled
INSERT INTO booking.seat_hold (id, buyer_id, idempotency_key, section_id, quantity, unit_price_minor_units, currency,
                               status, expires_at)
SELECT CAST('00000000-0000-0000-0000-0000000000' || id AS UUID),
       CAST('00000000-0000-0000-0000-0000000000' || buyer AS UUID), gen_random_uuid(),
       CAST('00000000-0000-0000-0000-0000000000' || section AS UUID), quantity, 4500, 'EUR', status,
       now() + minutes * INTERVAL '1 minute'
FROM (VALUES (31, 51, 11, 2, 'SOLD', -5),
             (32, 52, 12, 2, 'SOLD', -5),
             (33, 51, 11, 1, 'ACTIVE', 5),
             (34, 52, 12, 1, 'RELEASED', -5),
             (35, 53, 11, 2, 'EXPIRED', -5),
             (36, 53, 11, 1, 'RELEASED', -5),
             (37, 52, 12, 1, 'RELEASED', -5)) AS h (id, buyer, section, quantity, status, minutes);

INSERT INTO booking.seat (id, section_id, row_label, number, hold_id)
VALUES ('00000000-0000-0000-0000-000000000021', '00000000-0000-0000-0000-000000000012', 'A', 1, '00000000-0000-0000-0000-000000000032'),
       ('00000000-0000-0000-0000-000000000022', '00000000-0000-0000-0000-000000000012', 'A', 2, '00000000-0000-0000-0000-000000000032'),
       ('00000000-0000-0000-0000-000000000023', '00000000-0000-0000-0000-000000000012', 'A', 3, NULL),
       ('00000000-0000-0000-0000-000000000024', '00000000-0000-0000-0000-000000000012', 'A', 4, NULL);

INSERT INTO booking.held_seat (hold_id, seat_id)
VALUES ('00000000-0000-0000-0000-000000000032', '00000000-0000-0000-0000-000000000021'),
       ('00000000-0000-0000-0000-000000000032', '00000000-0000-0000-0000-000000000022'),
       ('00000000-0000-0000-0000-000000000034', '00000000-0000-0000-0000-000000000023'),
       ('00000000-0000-0000-0000-000000000037', '00000000-0000-0000-0000-000000000023');

INSERT INTO booking.buyer_allowance (buyer_id, show_id, tickets)
VALUES ('00000000-0000-0000-0000-000000000051', '00000000-0000-0000-0000-000000000001', 3),
       ('00000000-0000-0000-0000-000000000052', '00000000-0000-0000-0000-000000000001', 2),
       ('00000000-0000-0000-0000-000000000053', '00000000-0000-0000-0000-000000000001', 0);

INSERT INTO booking.order_process (id, hold_id, buyer_id, idempotency_key, request_hash, status, failure_reason,
                                   deadline_at)
SELECT CAST('00000000-0000-0000-0000-0000000000' || o.id AS UUID), h.id, h.buyer_id, gen_random_uuid(), 'hash',
       o.status, o.reason, now()
FROM (VALUES (41, 31, 'COMPLETED', NULL),
             (42, 32, 'COMPLETED', NULL),
             (43, 36, 'CANCELLED', 'PAYMENT_DECLINED'),
             (44, 34, 'REFUNDED', 'TICKETS_NOT_ISSUED'),
             (45, 37, 'CANCELLED', 'DEADLINE_PASSED')) AS o (id, hold, status, reason)
JOIN booking.seat_hold h ON h.id = CAST('00000000-0000-0000-0000-0000000000' || o.hold AS UUID);
