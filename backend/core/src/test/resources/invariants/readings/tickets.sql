-- Of Ticketing: the tickets of the shows, and the ones of these orders in any other show
SELECT order_id, show_id, seat_id
FROM ticketing.ticket
WHERE show_id = ANY(:shows) OR order_id = ANY(:orders)
