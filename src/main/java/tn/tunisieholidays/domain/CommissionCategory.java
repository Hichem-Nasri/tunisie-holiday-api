package tn.tunisieholidays.domain;

/**
 * Rubrique du site sur laquelle l'administrateur fixe un taux de commission. Les maisons d'hôtes se réservent
 * comme des hôtels mais ont leur propre taux.
 */
public enum CommissionCategory {
    HOTEL, GUEST_HOUSE, CAR, RENTAL, ACTIVITY, FLIGHT;

    /**
     * Rubrique d'une réservation, selon le type d'offre et, pour une chambre, le type d'établissement.
     */
    public static CommissionCategory of(OfferType offerType, HotelType hotelType) {
        return switch (offerType) {
            case HOTEL -> hotelType == HotelType.DAR ? GUEST_HOUSE : HOTEL;
            case CAR -> CAR;
            case RENTAL -> RENTAL;
            case ACTIVITY -> ACTIVITY;
            case FLIGHT -> FLIGHT;
        };
    }
}
