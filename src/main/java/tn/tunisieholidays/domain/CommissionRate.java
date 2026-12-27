package tn.tunisieholidays.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Taux de commission prélevé par la plateforme sur les réservations d'une rubrique.
 */
@Getter
@Setter
@Entity
@Table(name = "commission_rates")
public class CommissionRate {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "offer_type", length = 20)
    private CommissionCategory category;

    @Column(nullable = false, precision = 6, scale = 4)
    private BigDecimal rate;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
