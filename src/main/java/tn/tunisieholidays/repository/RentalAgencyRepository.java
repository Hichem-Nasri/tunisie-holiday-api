package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.RentalAgency;

import java.util.List;
import java.util.Optional;

public interface RentalAgencyRepository extends JpaRepository<RentalAgency, Long> {

    @Query("select a from RentalAgency a where a.partner.id = :partnerId order by a.name")
    List<RentalAgency> findByPartnerId(@Param("partnerId") Long partnerId);

    @Query("select a from RentalAgency a where a.id = :id and a.partner.id = :partnerId")
    Optional<RentalAgency> findOwned(@Param("id") Long id, @Param("partnerId") Long partnerId);
}
