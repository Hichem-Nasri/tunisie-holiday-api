package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.PartnerStatus;

import java.util.List;

public interface CarOfferRepository extends JpaRepository<CarOffer, Long> {

    @Query("""
            select c from CarOffer c join fetch c.partner p left join fetch c.agency a
            where c.active = true and p.status = :status and upper(c.pickupCode) = upper(:code)
              and (a is null or a.active = true)
            """)
    List<CarOffer> findActiveByPickup(@Param("code") String code, @Param("status") PartnerStatus status);

    @Query("""
            select c from CarOffer c join fetch c.partner p left join fetch c.agency a
            where c.active = true and p.status = :status and (a is null or a.active = true)
            order by c.price asc
            """)
    List<CarOffer> findActiveOrderByPrice(@Param("status") PartnerStatus status);

    @Query("""
            select distinct c.pickupCode, c.pickupLabel from CarOffer c left join c.agency a
            where c.active = true and c.partner.status = :status and (a is null or a.active = true)
            order by c.pickupLabel
            """)
    List<Object[]> findPickupLocations(@Param("status") PartnerStatus status);

    @Query("select c from CarOffer c left join fetch c.agency where c.partner.id = :partnerId order by c.createdAt desc")
    List<CarOffer> findByPartnerIdOrderByCreatedAtDesc(@Param("partnerId") Long partnerId);

    long countByAgencyId(Long agencyId);

    long countByPartnerId(Long partnerId);
}
