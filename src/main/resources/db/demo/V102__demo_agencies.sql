INSERT INTO rental_agencies (partner_id, name, location_code, location_label, address, phone, opening_hours, airport, active, created_at, updated_at)
SELECT DISTINCT c.partner_id,
       p.name || ' — ' || c.pickup_label,
       c.pickup_code,
       c.pickup_label,
       'Hall des arrivées, ' || c.pickup_label,
       p.phone,
       '7j/7, 06:00 – 23:00',
       true,
       true,
       now(),
       now()
FROM car_offers c
JOIN partners p ON p.id = c.partner_id;

UPDATE car_offers c
SET agency_id = a.id
FROM rental_agencies a
WHERE a.partner_id = c.partner_id AND a.location_code = c.pickup_code AND c.agency_id IS NULL;
