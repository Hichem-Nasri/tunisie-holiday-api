package tn.tunisieholidays.domain;

/**
 * Cycle de vie d'une réservation faite sur Tunisie-Holidays.
 */
public enum BookingStatus {
    AWAITING_PAYMENT, PENDING, CONFIRMED, REJECTED, CANCELLED, COMPLETED
}
