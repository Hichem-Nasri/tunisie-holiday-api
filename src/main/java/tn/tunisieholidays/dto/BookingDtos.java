package tn.tunisieholidays.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.tunisieholidays.domain.BookingStatus;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.domain.PaymentMethod;
import tn.tunisieholidays.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Contrats d'échange de la réservation en ligne : devis, création, suivi client, gestion partenaire et administration.
 */
public final class BookingDtos {

    private BookingDtos() {
    }

    /**
     * Paramètres du séjour ou de la location à chiffrer.
     */
    public record Stay(@NotNull LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
                       @Min(1) @Max(30) Integer guests, @Min(1) @Max(10) Integer rooms, String pickupCode,
                       String returnCode) {
    }

    /**
     * Lieu où le client peut récupérer le véhicule : agence du loueur ou zone de livraison.
     */
    public record PickupChoice(String code, String label, boolean delivery) {
    }

    public record QuoteView(OfferType offerType, Long offerId, String partnerName, String offerLabel,
                            String locationLabel, java.util.List<String> details, String imageUrl,
                            java.util.List<PickupChoice> pickupChoices, String pickupCode, String returnCode,
                            String conditions,
                            LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
                            int units, String unitLabel, int guests, Integer rooms, BigDecimal unitPrice,
                            BigDecimal totalAmount, String currency, boolean onlinePaymentAvailable,
                            BigDecimal onlineAmount, String onlineCurrency) {
    }

    public record BookingRequest(@NotNull OfferType offerType, @NotNull Long offerId, @NotNull LocalDate startDate,
                                 LocalDate endDate, LocalTime startTime, LocalTime endTime,
                                 @Min(1) @Max(30) Integer guests, @Min(1) @Max(10) Integer rooms,
                                 @Size(max = 20) String pickupCode,
                                 @Size(max = 20) String returnCode,
                                 @NotBlank @Size(max = 150) String customerName,
                                 @NotBlank @Email @Size(max = 180) String customerEmail,
                                 @NotBlank @Size(min = 6, max = 40) String customerPhone,
                                 @Size(max = 2000) String customerMessage,
                                 @NotNull PaymentMethod paymentMethod) {

        public Stay stay() {
            return new Stay(startDate, endDate, startTime, endTime, guests, rooms, pickupCode, returnCode);
        }
    }

    public record BookingView(String reference, String accessToken, BookingStatus status, PaymentMethod paymentMethod,
                              PaymentStatus paymentStatus, OfferType offerType, Long offerId, String partnerName,
                              String offerLabel, String locationLabel, String returnLabel,
                              LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
                              int units, int guests, Integer rooms, String customerName, BigDecimal unitPrice,
                              BigDecimal totalAmount, String currency, BigDecimal onlineAmount,
                              String onlineCurrency, String partnerNote, Instant createdAt, String checkoutUrl) {
    }

    public record PartnerBookingView(Long id, String reference, BookingStatus status, PaymentMethod paymentMethod,
                                     PaymentStatus paymentStatus, OfferType offerType, String offerLabel,
                                     String locationLabel, String returnLabel, LocalDate startDate, LocalDate endDate,
                                     LocalTime startTime, LocalTime endTime, int units, int guests, Integer rooms,
                                     String customerName, String customerEmail, String customerPhone,
                                     String customerMessage, BigDecimal totalAmount, String currency,
                                     BigDecimal commissionRate, BigDecimal commissionAmount, BigDecimal partnerAmount,
                                     String partnerNote, Instant createdAt, Instant decidedAt, Instant settledAt) {
    }

    public record AdminBookingView(Long id, String reference, BookingStatus status, PaymentMethod paymentMethod,
                                   PaymentStatus paymentStatus, String partnerName, OfferType offerType,
                                   String offerLabel, LocalDate startDate, String customerName,
                                   BigDecimal totalAmount, String currency, BigDecimal commissionRate,
                                   BigDecimal commissionAmount,
                                   BigDecimal partnerAmount, BigDecimal onlineAmount, String onlineCurrency,
                                   Instant createdAt, Instant settledAt) {
    }

    /**
     * Synthèse financière par devise : commissions à encaisser auprès des partenaires (paiements sur place)
     * et reversements dus aux partenaires (paiements en ligne encaissés par la plateforme).
     */
    public record FinanceLine(String currency, BigDecimal commissionsEarned, BigDecimal commissionsToCollect,
                              BigDecimal payoutsToPartners, long bookings) {
    }

    public record AdminBookings(java.util.List<AdminBookingView> bookings, java.util.List<FinanceLine> finance) {
    }

    public record DecisionRequest(@Size(max = 2000) String note) {
    }
}
