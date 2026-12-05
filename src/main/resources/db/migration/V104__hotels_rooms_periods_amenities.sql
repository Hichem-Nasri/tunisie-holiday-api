ALTER TABLE car_offers DROP COLUMN IF EXISTS price_high_season;
ALTER TABLE car_offers ADD COLUMN fleet_size INTEGER NOT NULL DEFAULT 1;

CREATE TABLE car_rate_periods (
    car_offer_id BIGINT         NOT NULL REFERENCES car_offers (id) ON DELETE CASCADE,
    name         VARCHAR(80)    NOT NULL,
    start_date   DATE           NOT NULL,
    end_date     DATE           NOT NULL,
    price        NUMERIC(12, 2) NOT NULL,
    CHECK (end_date >= start_date),
    CHECK (price > 0)
);
CREATE INDEX idx_car_rate_periods ON car_rate_periods (car_offer_id, start_date);

ALTER TABLE bookings ADD COLUMN return_label VARCHAR(250);
CREATE INDEX idx_booking_offer_dates ON bookings (offer_type, offer_id, start_date, end_date);

ALTER TABLE hotels ADD COLUMN owner_id BIGINT REFERENCES partners (id);
ALTER TABLE hotels ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'DRAFT';
ALTER TABLE hotels ADD COLUMN services TEXT;
ALTER TABLE hotels ADD COLUMN practical_info TEXT;
ALTER TABLE hotels ADD COLUMN check_in_time VARCHAR(5);
ALTER TABLE hotels ADD COLUMN check_out_time VARCHAR(5);
CREATE INDEX idx_hotels_owner ON hotels (owner_id);

CREATE TABLE hotel_room_types (
    id                BIGSERIAL PRIMARY KEY,
    hotel_id          BIGINT         NOT NULL REFERENCES hotels (id) ON DELETE CASCADE,
    category          VARCHAR(20)    NOT NULL,
    name              VARCHAR(120)   NOT NULL,
    capacity          INTEGER        NOT NULL CHECK (capacity BETWEEN 1 AND 12),
    quantity          INTEGER        NOT NULL CHECK (quantity BETWEEN 0 AND 2000),
    price             NUMERIC(12, 2) NOT NULL CHECK (price > 0),
    currency          VARCHAR(3)     NOT NULL,
    board             VARCHAR(20)    NOT NULL,
    free_cancellation BOOLEAN        NOT NULL DEFAULT FALSE,
    description       TEXT,
    size_m2           INTEGER,
    active            BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ    NOT NULL,
    updated_at        TIMESTAMPTZ    NOT NULL
);
CREATE INDEX idx_room_types_hotel ON hotel_room_types (hotel_id);

CREATE TABLE room_rate_periods (
    room_type_id BIGINT         NOT NULL REFERENCES hotel_room_types (id) ON DELETE CASCADE,
    name         VARCHAR(80)    NOT NULL,
    start_date   DATE           NOT NULL,
    end_date     DATE           NOT NULL,
    price        NUMERIC(12, 2) NOT NULL,
    CHECK (end_date >= start_date),
    CHECK (price > 0)
);
CREATE INDEX idx_room_rate_periods ON room_rate_periods (room_type_id, start_date);

CREATE TABLE room_availability (
    room_type_id BIGINT  NOT NULL REFERENCES hotel_room_types (id) ON DELETE CASCADE,
    day          DATE    NOT NULL,
    available    INTEGER NOT NULL CHECK (available >= 0),
    PRIMARY KEY (room_type_id, day)
);

CREATE TABLE hotel_photos (
    id           BIGSERIAL PRIMARY KEY,
    hotel_id     BIGINT       NOT NULL REFERENCES hotels (id) ON DELETE CASCADE,
    room_type_id BIGINT REFERENCES hotel_room_types (id) ON DELETE SET NULL,
    category     VARCHAR(20)  NOT NULL,
    url          VARCHAR(500) NOT NULL,
    caption      VARCHAR(200),
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    main         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_hotel_photos ON hotel_photos (hotel_id, sort_order);

UPDATE hotels h SET owner_id = (
    SELECT o.partner_id FROM hotel_offers o JOIN partners p ON p.id = o.partner_id
    WHERE o.hotel_id = h.id
    ORDER BY CASE WHEN p.type = 'HOTEL' THEN 0 ELSE 1 END, o.id
    LIMIT 1
);
UPDATE hotels h SET status = 'PUBLISHED'
WHERE EXISTS (SELECT 1 FROM hotel_offers o WHERE o.hotel_id = h.id AND o.active);

INSERT INTO hotel_room_types (hotel_id, category, name, capacity, quantity, price, currency, board, free_cancellation,
                              active, created_at, updated_at)
SELECT o.hotel_id,
       CASE o.max_guests WHEN 1 THEN 'SINGLE' WHEN 2 THEN 'DOUBLE' WHEN 3 THEN 'TRIPLE' WHEN 4 THEN 'QUADRUPLE' ELSE 'FAMILY' END,
       o.room_type, o.max_guests, 5, o.price, o.currency, o.board, o.free_cancellation, o.active, now(), now()
FROM hotel_offers o
JOIN hotels h ON h.id = o.hotel_id AND h.owner_id = o.partner_id;

INSERT INTO hotel_photos (hotel_id, category, url, sort_order, main, created_at, updated_at)
SELECT id, 'HOTEL', image_url, 0, TRUE, now(), now() FROM hotels WHERE image_url IS NOT NULL AND image_url <> '';

UPDATE hotel_offers SET active = FALSE;

CREATE TABLE rental_amenities (
    rental_offer_id BIGINT      NOT NULL REFERENCES rental_offers (id) ON DELETE CASCADE,
    amenity         VARCHAR(40) NOT NULL,
    PRIMARY KEY (rental_offer_id, amenity)
);
INSERT INTO rental_amenities SELECT id, 'POOL' FROM rental_offers WHERE pool;
INSERT INTO rental_amenities SELECT id, 'WIFI' FROM rental_offers WHERE wifi;
INSERT INTO rental_amenities SELECT id, 'SEA_VIEW' FROM rental_offers WHERE sea_view;
INSERT INTO rental_amenities SELECT id, 'AIR_CONDITIONING' FROM rental_offers;
INSERT INTO rental_amenities SELECT id, 'EQUIPPED' FROM rental_offers;
ALTER TABLE rental_offers DROP COLUMN pool;
ALTER TABLE rental_offers DROP COLUMN wifi;
ALTER TABLE rental_offers DROP COLUMN sea_view;
