package tn.tunisieholidays.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.PartnerStatus;

import java.util.List;
import java.util.Optional;

public interface CarOfferRepository extends JpaRepository<CarOffer, Long> {

    @Query("""
            select distinct c from CarOffer c join fetch c.partner p left join fetch c.agency a
            left join fetch c.deliveryZones
            where c.active = true and p.status = :status and (a is null or a.active = true)
              and (upper(c.pickupCode) = upper(:code)
                   or exists (select 1 from CarOffer c2 join c2.deliveryZones z
                              where c2 = c and upper(z.code) = upper(:code)))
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

    @Query("""
            select distinct z.code, z.label from CarOffer c join c.deliveryZones z left join c.agency a
            where c.active = true and c.partner.status = :status and (a is null or a.active = true)
            """)
    List<Object[]> findDeliveryLocations(@Param("status") PartnerStatus status);

    @Query("select c from CarOffer c left join fetch c.agency where c.partner.id = :partnerId order by c.createdAt desc")
    List<CarOffer> findByPartnerIdOrderByCreatedAtDesc(@Param("partnerId") Long partnerId);

    long countByAgencyId(Long agencyId);

    long countByPartnerId(Long partnerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CarOffer c where c.id = :id")
    Optional<CarOffer> lockById(@Param("id") Long id);
}
