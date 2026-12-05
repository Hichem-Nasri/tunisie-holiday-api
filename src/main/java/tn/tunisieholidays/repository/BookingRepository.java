package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.Booking;
import tn.tunisieholidays.domain.BookingStatus;
import tn.tunisieholidays.domain.OfferType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("select b from Booking b join fetch b.partner where b.reference = :reference")
    Optional<Booking> findByReference(@Param("reference") String reference);

    Optional<Booking> findByStripeSessionId(String stripeSessionId);

    @Query("""
            select b from Booking b join fetch b.partner
            where b.partner.id = :partnerId and b.status <> :hidden
            order by b.createdAt desc
            """)
    List<Booking> findForPartner(@Param("partnerId") Long partnerId, @Param("hidden") BookingStatus hidden);

    @Query("select b from Booking b join fetch b.partner order by b.createdAt desc")
    List<Booking> findAllWithPartner();

    long countByPartnerIdAndStatus(Long partnerId, BookingStatus status);

    /**
     * Réservations qui occupent du stock sur la période : en attente, confirmées, ou en cours de paiement depuis
     * moins de {@code paymentCutoff}.
     */
    @Query("""
            select b from Booking b
            where b.offerType = :type and b.offerId in :offerIds
              and b.startDate < :to and b.endDate > :from
              and (b.status in (tn.tunisieholidays.domain.BookingStatus.PENDING,
                                tn.tunisieholidays.domain.BookingStatus.CONFIRMED)
                   or (b.status = tn.tunisieholidays.domain.BookingStatus.AWAITING_PAYMENT
                       and b.createdAt > :paymentCutoff))
            """)
    List<Booking> findOccupying(@Param("type") OfferType type, @Param("offerIds") Collection<Long> offerIds,
                                @Param("from") LocalDate from, @Param("to") LocalDate to,
                                @Param("paymentCutoff") Instant paymentCutoff);

    @Query("select b from Booking b join fetch b.partner where b.offerType = :type and b.offerId in :offerIds order by b.createdAt desc")
    List<Booking> findByOffers(@Param("type") OfferType type, @Param("offerIds") Collection<Long> offerIds);
}
