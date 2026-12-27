INSERT INTO commission_rates (offer_type, rate)
SELECT 'GUEST_HOUSE', rate FROM commission_rates WHERE offer_type = 'HOTEL'
ON CONFLICT (offer_type) DO NOTHING;

INSERT INTO commission_rates (offer_type, rate)
VALUES ('GUEST_HOUSE', 0.07)
ON CONFLICT (offer_type) DO NOTHING;
