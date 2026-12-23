CREATE TABLE commission_rates (
    offer_type VARCHAR(20) PRIMARY KEY,
    rate       NUMERIC(6, 4) NOT NULL CHECK (rate >= 0 AND rate <= 1),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);

INSERT INTO commission_rates (offer_type, rate)
VALUES ('HOTEL', 0.07), ('CAR', 0.07), ('RENTAL', 0.07), ('ACTIVITY', 0.07), ('FLIGHT', 0.07);

CREATE TABLE platform_settings (
    id                   SMALLINT PRIMARY KEY CHECK (id = 1),
    subscription_enabled BOOLEAN        NOT NULL,
    subscription_price   NUMERIC(10, 2) NOT NULL CHECK (subscription_price >= 0),
    subscription_days    INTEGER        NOT NULL CHECK (subscription_days > 0),
    updated_at           TIMESTAMPTZ    NOT NULL DEFAULT now()
);

INSERT INTO platform_settings (id, subscription_enabled, subscription_price, subscription_days)
VALUES (1, FALSE, 29.00, 30);

ALTER TABLE partners ADD COLUMN subscription_ends_at TIMESTAMPTZ;

CREATE TABLE subscription_payments (
    id                BIGSERIAL PRIMARY KEY,
    partner_id        BIGINT         NOT NULL REFERENCES partners (id),
    method            VARCHAR(20)    NOT NULL,
    status            VARCHAR(20)    NOT NULL,
    amount            NUMERIC(10, 2) NOT NULL,
    currency          VARCHAR(3)     NOT NULL,
    days              INTEGER        NOT NULL,
    stripe_session_id VARCHAR(255) UNIQUE,
    period_start      TIMESTAMPTZ,
    period_end        TIMESTAMPTZ,
    paid_at           TIMESTAMPTZ,
    created_at        TIMESTAMPTZ    NOT NULL,
    updated_at        TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_subscription_payments_partner ON subscription_payments (partner_id);
