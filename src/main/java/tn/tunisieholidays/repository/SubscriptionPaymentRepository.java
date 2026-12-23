package tn.tunisieholidays.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import tn.tunisieholidays.domain.SubscriptionPayment;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPaymentRepository extends JpaRepository<SubscriptionPayment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SubscriptionPayment s join fetch s.partner where s.stripeSessionId = :sessionId")
    Optional<SubscriptionPayment> lockBySession(String sessionId);

    List<SubscriptionPayment> findByPartnerIdAndStatusOrderByPaidAtDesc(Long partnerId, SubscriptionPayment.Status status);
}
