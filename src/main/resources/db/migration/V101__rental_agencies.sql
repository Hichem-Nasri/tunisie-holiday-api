CREATE TABLE rental_agencies (
    id             BIGSERIAL PRIMARY KEY,
    partner_id     BIGINT       NOT NULL REFERENCES partners (id),
    name           VARCHAR(150) NOT NULL,
    location_code  VARCHAR(20)  NOT NULL,
    location_label VARCHAR(150) NOT NULL,
    address        VARCHAR(300),
    phone          VARCHAR(40),
    opening_hours  VARCHAR(200),
    airport        BOOLEAN      NOT NULL,
    active         BOOLEAN      NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_agency_partner ON rental_agencies (partner_id);
CREATE INDEX idx_agency_location ON rental_agencies (location_code);

ALTER TABLE car_offers ADD COLUMN agency_id BIGINT REFERENCES rental_agencies (id);
CREATE INDEX idx_car_agency ON car_offers (agency_id);
