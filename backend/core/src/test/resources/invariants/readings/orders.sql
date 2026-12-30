-- Of Booking: the orders of the shows, with what their holds say. The seats are the ones of the hold, also
-- when it already returned them
SELECT o.id, s.show_id, o.status, o.failure_reason, h.quantity, h.quantity * h.unit_price_minor_units AS price, h.currency,
       s.numbered, ARRAY(SELECT seat_id FROM booking.held_seat WHERE hold_id = h.id) AS seats
FROM booking.order_process o
JOIN booking.seat_hold h ON h.id = o.hold_id
JOIN booking.section s ON s.id = h.section_id
WHERE s.show_id = ANY(:shows)
