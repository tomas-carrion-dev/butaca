-- Invariant 4: a used ticket says when and with which device, and a valid one says neither
SELECT id AS ticket_id, status, checked_in_at, checked_in_device_id
FROM ticketing.ticket
WHERE show_id = ANY(:shows)
  AND num_nonnulls(checked_in_at, checked_in_device_id) <> CASE status WHEN 'USED' THEN 2 ELSE 0 END
