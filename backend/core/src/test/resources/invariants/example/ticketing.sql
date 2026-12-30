-- 71 was used. 73 and 74 have seats
INSERT INTO ticketing.ticket (id, order_id, position, buyer_id, show_id, show_title, venue, show_starts_at,
                              section_name, seat_id, seat_row, seat_number, attendee_name, status, checked_in_at,
                              checked_in_device_id)
SELECT CAST('00000000-0000-0000-0000-0000000000' || id AS UUID),
       CAST('00000000-0000-0000-0000-0000000000' || order_id AS UUID), position, gen_random_uuid(),
       '00000000-0000-0000-0000-000000000001', 'Example Show', 'Example Venue', now(), 'Section',
       CAST('00000000-0000-0000-0000-0000000000' || seat AS UUID), CASE WHEN seat IS NOT NULL THEN 'A' END, seat - 20,
       'Example Person', status, CASE status WHEN 'USED' THEN now() END,
       CASE status WHEN 'USED' THEN gen_random_uuid() END
FROM (VALUES (71, 41, 1, NULL, 'USED'),
             (72, 41, 2, NULL, 'VALID'),
             (73, 42, 1, 21, 'VALID'),
             (74, 42, 2, 22, 'VALID')) AS t (id, order_id, position, seat, status);
