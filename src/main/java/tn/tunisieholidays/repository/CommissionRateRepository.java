package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.tunisieholidays.domain.CommissionRate;
import tn.tunisieholidays.domain.OfferType;

public interface CommissionRateRepository extends JpaRepository<CommissionRate, OfferType> {
}
