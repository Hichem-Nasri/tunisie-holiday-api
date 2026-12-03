ALTER TABLE flight_offers ALTER COLUMN deeplink_url DROP NOT NULL;
ALTER TABLE hotel_offers ALTER COLUMN deeplink_url DROP NOT NULL;
ALTER TABLE car_offers ALTER COLUMN deeplink_url DROP NOT NULL;
ALTER TABLE rental_offers ALTER COLUMN deeplink_url DROP NOT NULL;
ALTER TABLE activity_offers ALTER COLUMN deeplink_url DROP NOT NULL;

CREATE TABLE bookings (
    id                    BIGSERIAL PRIMARY KEY,
    reference             VARCHAR(20)    NOT NULL UNIQUE,
    access_token          VARCHAR(64)    NOT NULL,
    offer_type            VARCHAR(20)    NOT NULL,
    offer_id              BIGINT         NOT NULL,
    partner_id            BIGINT         NOT NULL REFERENCES partners (id),
    offer_label           VARCHAR(250)   NOT NULL,
    location_label        VARCHAR(250),
    start_date            DATE           NOT NULL,
    end_date              DATE,
    start_time            TIME,
    end_time              TIME,
    units                 INTEGER        NOT NULL,
    guests                INTEGER        NOT NULL,
    rooms                 INTEGER,
    customer_name         VARCHAR(150)   NOT NULL,
    customer_email        VARCHAR(180)   NOT NULL,
    customer_phone        VARCHAR(40)    NOT NULL,
    customer_message      TEXT,
    unit_price            NUMERIC(12, 2) NOT NULL,
    total_amount          NUMERIC(12, 2) NOT NULL,
    currency              VARCHAR(3)     NOT NULL,
    commission_rate       NUMERIC(5, 4)  NOT NULL,
    commission_amount     NUMERIC(12, 2) NOT NULL,
    payment_method        VARCHAR(20)    NOT NULL,
    payment_status        VARCHAR(20)    NOT NULL,
    status                VARCHAR(20)    NOT NULL,
    online_amount         NUMERIC(12, 2),
    online_currency       VARCHAR(3),
    stripe_session_id     VARCHAR(255),
    stripe_payment_intent VARCHAR(255),
    partner_note          TEXT,
    decided_at            TIMESTAMPTZ,
    paid_at               TIMESTAMPTZ,
    settled_at            TIMESTAMPTZ,
    created_at            TIMESTAMPTZ    NOT NULL,
    updated_at            TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_booking_partner ON bookings (partner_id, created_at DESC);
CREATE INDEX idx_booking_status ON bookings (status);
CREATE INDEX idx_booking_session ON bookings (stripe_session_id);

ALTER TABLE car_offers ADD COLUMN price_high_season NUMERIC(12, 2);
ALTER TABLE car_offers ADD COLUMN min_license_years INTEGER NOT NULL DEFAULT 2;
ALTER TABLE car_offers ADD COLUMN min_rental_days INTEGER NOT NULL DEFAULT 1;
ALTER TABLE car_offers ADD COLUMN deposit_amount NUMERIC(12, 2);
ALTER TABLE car_offers ADD COLUMN rental_conditions TEXT;

CREATE TABLE car_offer_delivery_zones (
    car_offer_id BIGINT       NOT NULL REFERENCES car_offers (id) ON DELETE CASCADE,
    code         VARCHAR(20)  NOT NULL,
    label        VARCHAR(150) NOT NULL,
    PRIMARY KEY (car_offer_id, code)
);

CREATE INDEX idx_delivery_zone_code ON car_offer_delivery_zones (upper(code));
