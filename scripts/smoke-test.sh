#!/usr/bin/env bash
set -euo pipefail

API="${API:-http://localhost:8080}"
PICKUP="$(date -d '+20 days' +%F)"
DROPOFF="$(date -d '+24 days' +%F)"

fail() { echo "ÉCHEC : $*" >&2; exit 1; }
json() { curl -fsS -H 'Content-Type: application/json' "$@"; }

echo "==> Lieux de prise en charge"
json "$API/api/search/cars/locations" | jq -e 'length > 0' >/dev/null || fail "aucun lieu"

echo "==> Véhicule du loueur de démonstration"
PARTNER_TOKEN="$(json -X POST "$API/api/auth/login" -d '{"email":"loueur@demo.tn","password":"Partner@2026!"}' | jq -r '.token')"
OFFER="$(json -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/offers/CAR" | jq -c '[.[] | select(.active)][0]')"
OFFER_ID="$(echo "$OFFER" | jq -r '.id')"
PICKUP_CODE="$(echo "$OFFER" | jq -r '.pickupCode')"
[ "$OFFER_ID" != "null" ] || fail "aucune voiture pour loueur@demo.tn"

echo "==> Recherche de voitures (${PICKUP_CODE})"
CARS="$(json "$API/api/search/cars?location=${PICKUP_CODE}&pickupAt=${PICKUP}T10:00:00&dropoffAt=${DROPOFF}T10:00:00")"
echo "$CARS" | jq -e ".results[] | select(.offerId == ${OFFER_ID}) | .redirectUrl | startswith(\"/reserver/CAR/\")" >/dev/null || fail "lien de réservation"
echo "$CARS" | jq -e '.results[0] | has("agencyPhone") | not' >/dev/null || fail "téléphone d'agence exposé"

echo "==> Devis"
QUOTE="$(json "$API/api/bookings/quote?type=CAR&offerId=${OFFER_ID}&startDate=${PICKUP}&endDate=${DROPOFF}&startTime=10:00&endTime=10:00&track=true")"
echo "$QUOTE" | jq -e '.units == 4 and .totalAmount > 0' >/dev/null || fail "devis incorrect : $QUOTE"

echo "==> Réservation avec paiement sur place"
BOOKING="$(json -X POST "$API/api/bookings" -d "{
  \"offerType\":\"CAR\",\"offerId\":${OFFER_ID},\"startDate\":\"${PICKUP}\",\"endDate\":\"${DROPOFF}\",
  \"startTime\":\"10:00\",\"endTime\":\"10:00\",\"customerName\":\"Client Test\",
  \"customerEmail\":\"client@example.com\",\"customerPhone\":\"+33600000000\",\"paymentMethod\":\"ONSITE\"}")"
REF="$(echo "$BOOKING" | jq -r '.reference')"
TOKEN="$(echo "$BOOKING" | jq -r '.accessToken')"
echo "$BOOKING" | jq -e '.status == "PENDING"' >/dev/null || fail "statut initial : $BOOKING"

echo "==> Suivi client"
json "$API/api/bookings/${REF}?token=${TOKEN}" | jq -e ".reference == \"${REF}\"" >/dev/null || fail "suivi"
curl -s -o /dev/null -w '%{http_code}' "$API/api/bookings/${REF}?token=faux" | grep -q 404 || fail "jeton non vérifié"

echo "==> Traitement par le loueur"
LIST="$(json -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/bookings")"
BOOKING_ID="$(echo "$LIST" | jq -r ".[] | select(.reference == \"${REF}\") | .id")"
[ -n "$BOOKING_ID" ] || fail "réservation absente de l'espace loueur"
echo "$LIST" | jq -e ".[] | select(.id == ${BOOKING_ID}) | .customerPhone == null" >/dev/null || fail "contact client visible avant confirmation"
json -X POST -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/bookings/${BOOKING_ID}/confirm" -d '{"note":"À bientôt"}' \
  | jq -e '.status == "CONFIRMED" and .customerPhone != null' >/dev/null || fail "confirmation"
json -X POST -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/bookings/${BOOKING_ID}/complete" \
  | jq -e '.status == "COMPLETED" and .paymentStatus == "PAID"' >/dev/null || fail "clôture"

echo "==> Commissions côté administration"
ADMIN_TOKEN="$(json -X POST "$API/api/auth/login" -d "{\"email\":\"admin@tunisie-holidays.com\",\"password\":\"${ADMIN_PASSWORD}\"}" | jq -r '.token')"
json -H "Authorization: Bearer ${ADMIN_TOKEN}" "$API/api/admin/bookings" \
  | jq -e '.finance[0].commissionsToCollect > 0' >/dev/null || fail "commission"

echo "==> Offre voiture avec tarifs saisonniers et zones de livraison"
CREATED="$(json -X POST -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/offers/CAR" -d '{
  "pickupCode":"TUN","pickupLabel":"Aéroport Tunis-Carthage","category":"COMPACT","model":"Test Saison",
  "seats":5,"doors":5,"bags":2,"transmission":"MANUAL","airConditioning":true,"unlimitedMileage":true,
  "freeCancellation":false,"minDriverAge":21,"price":90,"currency":"TND","priceHighSeason":130,
  "minLicenseYears":3,"minRentalDays":2,"depositAmount":500,"rentalConditions":"Carburant plein/plein",
  "deliveryZones":[{"code":"HAMMAMET","label":"Hammamet"},{"code":"NBE","label":"Aéroport Enfidha-Hammamet"}]}')"
echo "$CREATED" | jq -e '(.deliveryZones | length) == 2 and .minRentalDays == 2' >/dev/null || fail "création : $CREATED"
json "$API/api/search/cars?location=HAMMAMET&pickupAt=${PICKUP}T10:00:00&dropoffAt=${DROPOFF}T10:00:00" \
  | jq -e '[.results[] | select(.model == "Test Saison" and .delivered == true)] | length == 1' >/dev/null \
  || fail "véhicule absent de sa zone de livraison"

echo "Tous les contrôles sont passés."
