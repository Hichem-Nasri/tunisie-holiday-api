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
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Réservation d'une offre partenaire faite par un client sur le site, payée sur place ou en ligne.
 */
@Getter
@Setter
@Entity
@Table(name = "bookings")
public class Booking extends BaseEntity {

    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @Column(nullable = false, length = 64)
    private String accessToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OfferType offerType;

    @Column(nullable = false)
    private Long offerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "partner_id", nullable = false)
    private Partner partner;

    @Column(nullable = false, length = 250)
    private String offerLabel;

    @Column(length = 250)
    private String locationLabel;

    @Column(length = 250)
    private String returnLabel;

    @Column(nullable = false)
    private LocalDate startDate;

    private LocalDate endDate;

    private LocalTime startTime;

    private LocalTime endTime;

    @Column(nullable = false)
    private int units;

    @Column(nullable = false)
    private int guests;

    private Integer rooms;

    @Column(nullable = false, length = 150)
    private String customerName;

    @Column(nullable = false, length = 180)
    private String customerEmail;

    @Column(nullable = false, length = 40)
    private String customerPhone;

    @Column(columnDefinition = "text")
    private String customerMessage;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal commissionRate;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal commissionAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(precision = 12, scale = 2)
    private BigDecimal onlineAmount;

    @Column(length = 3)
    private String onlineCurrency;

    private String stripeSessionId;

    private String stripePaymentIntent;

    @Column(columnDefinition = "text")
    private String partnerNote;

    private Instant decidedAt;

    private Instant paidAt;

    private Instant settledAt;
}
