package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.tunisieholidays.domain.Partner;
import tn.tunisieholidays.domain.PartnerStatus;

import java.util.List;

public interface PartnerRepository extends JpaRepository<Partner, Long> {

    List<Partner> findByStatusOrderByCreatedAtDesc(PartnerStatus status);

    List<Partner> findAllByOrderByCreatedAtDesc();

    long countByStatus(PartnerStatus status);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from Partner p where p.id = :id")
    java.util.Optional<Partner> lockById(Long id);

    List<Partner> findByStatusAndSubscriptionEndsAtBefore(PartnerStatus status, java.time.Instant limit);
}
