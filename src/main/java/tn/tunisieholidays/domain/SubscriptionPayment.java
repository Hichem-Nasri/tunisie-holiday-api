package tn.tunisieholidays.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import tn.tunisieholidays.common.BaseEntity;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Paiement d'une période d'abonnement d'un partenaire, en ligne ou enregistré par l'administrateur.
 */
@Getter
@Setter
@Entity
@Table(name = "subscription_payments")
public class SubscriptionPayment extends BaseEntity {

    /**
     * Origine du paiement.
     */
    public enum Method { ONLINE, MANUAL }

    /**
     * État du paiement.
     */
    public enum Status { PENDING, PAID }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "partner_id")
    private Partner partner;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Method method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private int days;

    private String stripeSessionId;

    private Instant periodStart;

    private Instant periodEnd;

    private Instant paidAt;
}
