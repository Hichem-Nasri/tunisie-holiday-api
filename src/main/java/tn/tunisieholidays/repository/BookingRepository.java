package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.Booking;
import tn.tunisieholidays.domain.BookingStatus;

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
}
