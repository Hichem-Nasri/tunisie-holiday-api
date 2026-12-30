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

echo "==> Périodes tarifaires qui se chevauchent refusées"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/offers/CAR" -d '{
  "pickupCode":"TUN","pickupLabel":"Aéroport Tunis-Carthage","category":"COMPACT","model":"Test Chevauchement",
  "seats":5,"doors":5,"bags":2,"transmission":"MANUAL","airConditioning":true,"unlimitedMileage":true,
  "freeCancellation":false,"minDriverAge":21,"price":90,"currency":"TND",
  "ratePeriods":[{"name":"Moyenne","startDate":"2027-04-01","endDate":"2027-06-30","price":110},
                 {"name":"Haute","startDate":"2027-06-30","endDate":"2027-08-31","price":150}]}')"
[ "$CODE" = "400" ] || fail "chevauchement accepté (HTTP $CODE)"

echo "==> Véhicule avec périodes, zones de livraison et stock d'un seul exemplaire"
YEAR="$(date -d '+20 days' +%Y)"
CREATED="$(json -X POST -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/offers/CAR" -d "{
  \"pickupCode\":\"TUN\",\"pickupLabel\":\"Aéroport Tunis-Carthage\",\"category\":\"COMPACT\",\"model\":\"Test Saison\",
  \"seats\":5,\"doors\":5,\"bags\":2,\"transmission\":\"MANUAL\",\"airConditioning\":true,\"unlimitedMileage\":true,
  \"freeCancellation\":false,\"minDriverAge\":21,\"price\":90,\"currency\":\"TND\",\"fleetSize\":1,
  \"ratePeriods\":[{\"name\":\"Période test\",\"startDate\":\"${PICKUP}\",\"endDate\":\"${DROPOFF}\",\"price\":150}],
  \"minLicenseYears\":3,\"minRentalDays\":2,\"depositAmount\":500,\"rentalConditions\":\"Carburant plein/plein\",
  \"deliveryZones\":[{\"code\":\"HAMMAMET\",\"label\":\"Hammamet\"},{\"code\":\"NBE\",\"label\":\"Aéroport Enfidha-Hammamet\"}]}")"
echo "$CREATED" | jq -e '(.deliveryZones | length) == 2 and (.ratePeriods | length) == 1 and .fleetSize == 1' >/dev/null || fail "création : $CREATED"
SEASON_ID="$(echo "$CREATED" | jq -r '.id')"

echo "==> Aller simple Tunis-Carthage → Enfidha avec tarif de période"
ONE_WAY="$(json "$API/api/search/cars?location=TUN&returnLocation=NBE&pickupAt=${PICKUP}T10:00:00&dropoffAt=${DROPOFF}T10:00:00")"
echo "$ONE_WAY" | jq -e "[.results[] | select(.offerId == ${SEASON_ID} and .pricePerDay == 150 and .returnLabel != null)] | length == 1" >/dev/null \
  || fail "aller simple ou tarif de période : $(echo "$ONE_WAY" | jq -c '[.results[] | {offerId, pricePerDay, returnLabel}]')"
json "$API/api/search/cars?location=HAMMAMET&pickupAt=${PICKUP}T10:00:00&dropoffAt=${DROPOFF}T10:00:00" \
  | jq -e "[.results[] | select(.offerId == ${SEASON_ID} and .delivered == true)] | length == 1" >/dev/null \
  || fail "véhicule absent de sa zone de livraison"

echo "==> Réservation du seul exemplaire puis double réservation refusée"
SEASON_BOOKING="{\"offerType\":\"CAR\",\"offerId\":${SEASON_ID},\"startDate\":\"${PICKUP}\",\"endDate\":\"${DROPOFF}\",
  \"startTime\":\"10:00\",\"endTime\":\"10:00\",\"pickupCode\":\"TUN\",\"returnCode\":\"NBE\",\"customerName\":\"Client Test\",
  \"customerEmail\":\"client@example.com\",\"customerPhone\":\"+33600000000\",\"paymentMethod\":\"ONSITE\"}"
json -X POST "$API/api/bookings" -d "$SEASON_BOOKING" | jq -e '.returnLabel != null and .totalAmount == 600' >/dev/null || fail "réservation aller simple"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' "$API/api/bookings" -d "$SEASON_BOOKING")"
[ "$CODE" = "400" ] || fail "double réservation acceptée (HTTP $CODE)"
json "$API/api/search/cars?location=TUN&pickupAt=${PICKUP}T10:00:00&dropoffAt=${DROPOFF}T10:00:00" \
  | jq -e "[.results[] | select(.offerId == ${SEASON_ID})] | length == 0" >/dev/null || fail "véhicule complet encore proposé"

echo "==> Espace hôtelier : cloisonnement entre partenaires"
AGENCY_TOKEN="$(json -X POST "$API/api/auth/login" -d '{"email":"agence@demo.tn","password":"Partner@2026!"}' | jq -r '.token')"
MINE="$(json -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels")"
echo "$MINE" | jq -e 'length > 0' >/dev/null || fail "aucun hôtel pour agence@demo.tn"
OTHER_ID="$(json -H "Authorization: Bearer ${ADMIN_TOKEN}" "$API/api/admin/hotels" | jq -r '[.[] | select(.ownerName != null and .ownerName != "Carthage Voyages")][0].id')"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${OTHER_ID}")"
[ "$CODE" = "404" ] || fail "accès à l'hôtel d'un autre partenaire (HTTP $CODE)"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X PUT -H 'Content-Type: application/json' -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${OTHER_ID}" -d '{"name":"Piraté","destinationId":1,"type":"HOTEL","stars":3}')"
[ "$CODE" = "404" ] || fail "modification de l'hôtel d'un autre partenaire (HTTP $CODE)"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/hotels")"
[ "$CODE" = "403" ] || fail "un loueur accède à la gestion hôtelière (HTTP $CODE)"

echo "==> Création d'un hôtel, photo, chambre, publication"
DEST_ID="$(json "$API/api/destinations" | jq -r '[.[] | select(.slug == "hammamet")][0].id')"
HOTEL="$(json -X POST -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels" -d "{
  \"name\":\"Hôtel Test Smoke\",\"destinationId\":${DEST_ID},\"type\":\"HOTEL\",\"stars\":4,\"description\":\"Test\",
  \"checkInTime\":\"14:00\",\"checkOutTime\":\"12:00\",\"amenities\":[\"POOL\",\"WIFI\"]}")"
HOTEL_ID="$(echo "$HOTEL" | jq -r '.id')"
echo "$HOTEL" | jq -e '.status == "DRAFT"' >/dev/null || fail "statut initial de l'hôtel"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X PATCH -H 'Content-Type: application/json' -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}/status" -d '{"status":"PUBLISHED"}')"
[ "$CODE" = "400" ] || fail "publication sans photo acceptée (HTTP $CODE)"
printf '\x89PNG\r\n\x1a\n0000000000000000' > /tmp/smoke.png
PHOTO="$(curl -fsS -H "Authorization: Bearer ${AGENCY_TOKEN}" -F "file=@/tmp/smoke.png;type=image/png" -F category=POOL "$API/api/partner/hotels/${HOTEL_ID}/photos")"
PHOTO_URL="$(echo "$PHOTO" | jq -r '.url')"
echo "$PHOTO" | jq -e '.main == true' >/dev/null || fail "première photo non principale"
curl -fsS -o /dev/null "$API${PHOTO_URL}" || fail "photo non servie"
printf 'pas une image' > /tmp/smoke.txt
CODE="$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer ${AGENCY_TOKEN}" -F "file=@/tmp/smoke.txt;type=image/png" "$API/api/partner/hotels/${HOTEL_ID}/photos")"
[ "$CODE" = "400" ] || fail "fichier non image accepté (HTTP $CODE)"
ROOM="$(json -X POST -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}/rooms" -d "{
  \"category\":\"DOUBLE\",\"name\":\"Chambre double vue mer\",\"capacity\":2,\"quantity\":1,\"price\":200,\"currency\":\"TND\",
  \"board\":\"BREAKFAST\",\"freeCancellation\":true,\"active\":true,
  \"ratePeriods\":[{\"name\":\"Période test\",\"startDate\":\"${PICKUP}\",\"endDate\":\"${DROPOFF}\",\"price\":250}]}")"
ROOM_ID="$(echo "$ROOM" | jq -r '.id')"
json -X PATCH -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}/status" -d '{"status":"PUBLISHED"}' \
  | jq -e '.status == "PUBLISHED"' >/dev/null || fail "publication"

echo "==> Recherche hôtelière avec type de chambre et stock"
H_SEARCH="$API/api/search/hotels?q=hammamet&checkIn=${PICKUP}&checkOut=${DROPOFF}&adults=2&rooms=1&roomCategories=DOUBLE"
json "$H_SEARCH" | jq -e "[.results[] | select(.hotelId == ${HOTEL_ID}) | .offers[] | select(.offerId == ${ROOM_ID} and .totalPrice == 1000)] | length == 1" >/dev/null \
  || fail "hôtel ou tarif de période absent : $(json "$H_SEARCH" | jq -c "[.results[] | select(.hotelId == ${HOTEL_ID})]")"
json "$API/api/search/hotels?q=hammamet&checkIn=${PICKUP}&checkOut=${DROPOFF}&adults=3&rooms=1" \
  | jq -e "[.results[] | select(.hotelId == ${HOTEL_ID})] | length == 0" >/dev/null || fail "chambre double proposée à 3 adultes"

echo "==> Maisons d'hôtes séparées des hôtels"
hotel_payload() { echo "{\"name\":\"Hôtel Test Smoke\",\"destinationId\":${DEST_ID},\"type\":\"$1\",\"stars\":$2,\"description\":\"Test\",\"checkInTime\":\"14:00\",\"checkOutTime\":\"12:00\",\"amenities\":[\"POOL\",\"WIFI\"]}"; }
json -X PUT -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}" -d "$(hotel_payload DAR 0)" \
  | jq -e '.type == "DAR" and .stars == 0' >/dev/null || fail "passage en maison d'hôtes non classée"
G_BASE="$API/api/search/hotels?q=hammamet&checkIn=${PICKUP}&checkOut=${DROPOFF}&adults=2&rooms=1"
json "$G_BASE" | jq -e "([.results[] | select(.hotelId == ${HOTEL_ID})] | length == 0) and ([.results[] | select(.type == \"DAR\")] | length == 0)" >/dev/null \
  || fail "maison d'hôtes listée parmi les hôtels"
json "${G_BASE}&category=GUEST_HOUSE" | jq -e "([.results[] | select(.hotelId == ${HOTEL_ID})] | length == 1) and ([.results[] | select(.type != \"DAR\")] | length == 0)" >/dev/null \
  || fail "rubrique maisons d'hôtes"
json -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels" | jq -e ".[] | select(.id == ${HOTEL_ID}) | .type == \"DAR\"" >/dev/null || fail "type dans la liste partenaire"
json -X PUT -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}" -d "$(hotel_payload HOTEL 4)" >/dev/null
json "$API/api/hotels/${HOTEL_ID}?checkIn=${PICKUP}&checkOut=${DROPOFF}&adults=2" | jq -e '.rooms[0].available == 1 and (.photos | length) == 1' >/dev/null \
  || fail "fiche publique"

echo "==> Réservation de la dernière chambre puis double réservation refusée"
ROOM_BOOKING="{\"offerType\":\"HOTEL\",\"offerId\":${ROOM_ID},\"startDate\":\"${PICKUP}\",\"endDate\":\"${DROPOFF}\",\"guests\":2,
  \"rooms\":1,\"customerName\":\"Client Hôtel\",\"customerEmail\":\"client@example.com\",\"customerPhone\":\"+33600000000\",
  \"paymentMethod\":\"ONSITE\"}"
json -X POST "$API/api/bookings" -d "$ROOM_BOOKING" | jq -e '.status == "PENDING" and .totalAmount == 1000' >/dev/null || fail "réservation chambre"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' "$API/api/bookings" -d "$ROOM_BOOKING")"
[ "$CODE" = "400" ] || fail "surréservation acceptée (HTTP $CODE)"
json "$H_SEARCH" | jq -e "[.results[] | select(.hotelId == ${HOTEL_ID})] | length == 0" >/dev/null || fail "hôtel complet encore proposé"
json -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}/rooms/${ROOM_ID}/availability?from=${PICKUP}&to=${PICKUP}" \
  | jq -e '.[0].booked == 1 and .[0].free == 0' >/dev/null || fail "calendrier de disponibilité"

echo "==> Fermeture de dates par l'hôtelier"
json -X PUT -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}/rooms/${ROOM_ID}" -d '{
  "category":"DOUBLE","name":"Chambre double vue mer","capacity":2,"quantity":3,"price":200,"currency":"TND",
  "board":"BREAKFAST","freeCancellation":true,"active":true,"ratePeriods":[]}' >/dev/null
CLOSE_FROM="$(date -d '+40 days' +%F)"; CLOSE_TO="$(date -d '+42 days' +%F)"
json -X PUT -H "Authorization: Bearer ${AGENCY_TOKEN}" "$API/api/partner/hotels/${HOTEL_ID}/rooms/${ROOM_ID}/availability" \
  -d "{\"from\":\"${CLOSE_FROM}\",\"to\":\"${CLOSE_TO}\",\"available\":0}" | jq -e '.[0].free == 0' >/dev/null || fail "fermeture"
json "$API/api/search/hotels?q=hammamet&checkIn=${CLOSE_FROM}&checkOut=${CLOSE_TO}&adults=2" \
  | jq -e "[.results[] | select(.hotelId == ${HOTEL_ID})] | length == 0" >/dev/null || fail "hôtel fermé encore proposé"

echo "==> Locations de vacances filtrées par équipements"
RENTALS="$(json "$API/api/search/rentals?q=hammamet&checkIn=${PICKUP}&checkOut=${DROPOFF}&guests=2&amenities=POOL")"
echo "$RENTALS" | jq -e '[.results[] | select((.amenities | index("POOL")) == null)] | length == 0' >/dev/null || fail "filtre piscine"

echo "==> Commission par catégorie"
AUTH_ADMIN=(-H "Authorization: Bearer ${ADMIN_TOKEN}")
SETTINGS="$(json "${AUTH_ADMIN[@]}" "$API/api/admin/settings")"
echo "$SETTINGS" | jq -e '.commissionPercents.CAR == 7 and .commissionPercents.GUEST_HOUSE == 7 and .subscriptionEnabled == false' >/dev/null || fail "réglages initiaux : $SETTINGS"
json -X PUT "${AUTH_ADMIN[@]}" "$API/api/admin/settings" -d '{"commissionPercents":{"CAR":12.5,"HOTEL":10},"subscriptionEnabled":true,"subscriptionPrice":19,"subscriptionDays":30}' \
  | jq -e '.commissionPercents.CAR == 12.5 and .commissionPercents.HOTEL == 10 and .commissionPercents.RENTAL == 7 and .subscriptionEnabled' >/dev/null || fail "mise à jour des réglages"
C_START="$(date -d '+60 days' +%F)"; C_END="$(date -d '+62 days' +%F)"
CREF="$(json -X POST "$API/api/bookings" -d "{
  \"offerType\":\"CAR\",\"offerId\":${OFFER_ID},\"startDate\":\"${C_START}\",\"endDate\":\"${C_END}\",
  \"startTime\":\"10:00\",\"endTime\":\"10:00\",\"customerName\":\"Client Commission\",
  \"customerEmail\":\"commission@example.com\",\"customerPhone\":\"+33600000001\",\"paymentMethod\":\"ONSITE\"}" | jq -r '.reference')"
json "${AUTH_ADMIN[@]}" "$API/api/admin/bookings" \
  | jq -e ".bookings[] | select(.reference == \"${CREF}\") | .commissionRate == 0.125 and ((.commissionAmount * 1000 | round) == (.totalAmount * 125 | round))" >/dev/null || fail "commission voiture à 12,5 %"

echo "==> Commission propre à un partenaire"
LOUEUR_PID="$(json -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/me" | jq -r '.id')"
json -X PATCH "${AUTH_ADMIN[@]}" "$API/api/admin/partners/${LOUEUR_PID}/commission" -d '{"percent":5}' | jq -e '.commissionRate == 0.05' >/dev/null || fail "commission partenaire"
P_START="$(date -d '+70 days' +%F)"; P_END="$(date -d '+72 days' +%F)"
PREF="$(json -X POST "$API/api/bookings" -d "{
  \"offerType\":\"CAR\",\"offerId\":${OFFER_ID},\"startDate\":\"${P_START}\",\"endDate\":\"${P_END}\",
  \"startTime\":\"10:00\",\"endTime\":\"10:00\",\"customerName\":\"Client Partenaire\",
  \"customerEmail\":\"partenaire@example.com\",\"customerPhone\":\"+33600000002\",\"paymentMethod\":\"ONSITE\"}" | jq -r '.reference')"
json "${AUTH_ADMIN[@]}" "$API/api/admin/bookings" | jq -e ".bookings[] | select(.reference == \"${PREF}\") | .commissionRate == 0.05" >/dev/null || fail "taux du partenaire non appliqué"
json -X PATCH "${AUTH_ADMIN[@]}" "$API/api/admin/partners/${LOUEUR_PID}/commission" -d '{"percent":null}' | jq -e '.commissionRate == null' >/dev/null || fail "retour au taux de la rubrique"

echo "==> Coup de cœur"
curl -fsS -o /dev/null -X PATCH -H 'Content-Type: application/json' "${AUTH_ADMIN[@]}" "$API/api/admin/hotels/${HOTEL_ID}/featured" -d '{"featured":true}' || fail "coup de cœur hôtel"
F_IN="$(date -d '+90 days' +%F)"; F_OUT="$(date -d '+92 days' +%F)"
json "$API/api/search/hotels?q=hammamet&checkIn=${F_IN}&checkOut=${F_OUT}&adults=1&rooms=1" | jq -e ".results[0].hotelId == ${HOTEL_ID} and .results[0].featured" >/dev/null || fail "coup de cœur en tête"
RENTAL_ADMIN_ID="$(json "${AUTH_ADMIN[@]}" "$API/api/admin/rentals" | jq -r '.[0].id')"
curl -fsS -o /dev/null -X PATCH -H 'Content-Type: application/json' "${AUTH_ADMIN[@]}" "$API/api/admin/rentals/${RENTAL_ADMIN_ID}/featured" -d '{"featured":true}' || fail "coup de cœur location"
json "${AUTH_ADMIN[@]}" "$API/api/admin/rentals" | jq -e ".[] | select(.id == ${RENTAL_ADMIN_ID}) | .featured" >/dev/null || fail "coup de cœur location enregistré"

echo "==> Abonnement exigé après validation"
SUB_EMAIL="abonnement-$(date +%s)@example.com"
json -X POST "$API/api/auth/register-partner" -d "{\"partnerName\":\"Partenaire Abonné\",\"type\":\"CAR_RENTAL\",\"contactName\":\"Test\",\"email\":\"${SUB_EMAIL}\",\"password\":\"Abonne@2026\"}" >/dev/null
SUB_ID="$(json "${AUTH_ADMIN[@]}" "$API/api/admin/partners?status=PENDING" | jq -r ".[] | select(.email == \"${SUB_EMAIL}\") | .id")"
[ -n "$SUB_ID" ] || fail "partenaire à valider introuvable"
json -X PATCH "${AUTH_ADMIN[@]}" "$API/api/admin/partners/${SUB_ID}/status" -d '{"status":"ACTIVE"}' \
  | jq -e '.status == "VALIDATED"' >/dev/null || fail "validation sans abonnement"
SUB_TOKEN="$(json -X POST "$API/api/auth/login" -d "{\"email\":\"${SUB_EMAIL}\",\"password\":\"Abonne@2026\"}" | jq -r '.token')"
json -H "Authorization: Bearer ${SUB_TOKEN}" "$API/api/partner/subscription" \
  | jq -e '.required and (.active | not) and .status == "VALIDATED" and .price == 19 and .days == 30' >/dev/null || fail "abonnement côté partenaire"
json -X POST "${AUTH_ADMIN[@]}" "$API/api/admin/partners/${SUB_ID}/subscription" -d '{"days":30,"amount":19}' \
  | jq -e '.status == "ACTIVE" and .subscriptionEndsAt != null' >/dev/null || fail "paiement hors ligne"
json -H "Authorization: Bearer ${SUB_TOKEN}" "$API/api/partner/subscription" \
  | jq -e '.active and (.payments | length) == 1' >/dev/null || fail "abonnement actif"
json -X PUT "${AUTH_ADMIN[@]}" "$API/api/admin/settings" -d '{"commissionPercents":{},"subscriptionEnabled":false,"subscriptionPrice":19,"subscriptionDays":30}' >/dev/null

echo "==> L'administrateur gère les annonces d'un partenaire"
LOUEUR_ID="$(json -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/partner/me" | jq -r '.id')"
IMP_TOKEN="$(json -X POST -H "Authorization: Bearer ${ADMIN_TOKEN}" "$API/api/admin/partners/${LOUEUR_ID}/impersonate" | jq -r '.token')"
json -H "Authorization: Bearer ${IMP_TOKEN}" "$API/api/partner/offers/CAR" | jq -e "[.[] | select(.id == ${OFFER_ID})] | length == 1" >/dev/null || fail "accès admin aux annonces du partenaire"
CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer ${PARTNER_TOKEN}" "$API/api/admin/partners/${LOUEUR_ID}/impersonate")"
[ "$CODE" = "403" ] || fail "un partenaire ouvre l'espace d'un autre (HTTP $CODE)"

echo "==> Chalets et offres de la page d'accueil"
json "$API/api/search/rentals?q=hammamet&checkIn=${PICKUP}&checkOut=${DROPOFF}&guests=2&types=CHALET" | jq -e '.results | type == "array"' >/dev/null || fail "type chalet"
json "$API/api/catalog/deals" | jq -e '[.[] | select(.type == "HOTEL")] | all(.searchPath | startswith("/hotel/"))' >/dev/null || fail "lien direct vers l'établissement"

echo "Tous les contrôles sont passés."
