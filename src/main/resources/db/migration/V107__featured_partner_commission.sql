ALTER TABLE hotels ADD COLUMN featured BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE rental_offers ADD COLUMN featured BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE partners ADD COLUMN commission_rate NUMERIC(6, 4) CHECK (commission_rate IS NULL OR (commission_rate >= 0 AND commission_rate <= 1));
UPDATE hotels SET stars = 0 WHERE type = 'DAR';
