package tn.tunisieholidays.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Réglages globaux de la plateforme, sur une ligne unique : abonnement des partenaires.
 */
@Getter
@Setter
@Entity
@Table(name = "platform_settings")
public class PlatformSettings {

    public static final short SINGLETON_ID = 1;

    @Id
    private Short id;

    @Column(nullable = false)
    private boolean subscriptionEnabled;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subscriptionPrice;

    @Column(nullable = false)
    private int subscriptionDays;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
