package tn.tunisieholidays.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Véhicule proposé à la location par un loueur, rattaché à une agence et livrable dans plusieurs zones.
 */
@Getter
@Setter
@Entity
@Table(name = "car_offers")
public class CarOffer extends BaseOffer {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agency_id")
    private RentalAgency agency;

    @Column(nullable = false, length = 20)
    private String pickupCode;

    @Column(nullable = false, length = 150)
    private String pickupLabel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CarCategory category;

    @Column(nullable = false, length = 100)
    private String model;

    @Column(nullable = false)
    private int seats;

    @Column(nullable = false)
    private int doors;

    @Column(nullable = false)
    private int bags;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Transmission transmission;

    @Column(nullable = false)
    private boolean airConditioning;

    @Column(nullable = false)
    private boolean unlimitedMileage;

    @Column(nullable = false)
    private boolean freeCancellation;

    @Column(nullable = false)
    private int minDriverAge;

    @Column(length = 500)
    private String imageUrl;

    @Column(nullable = false)
    private int fleetSize = 1;

    @ElementCollection
    @CollectionTable(name = "car_rate_periods", joinColumns = @JoinColumn(name = "car_offer_id"))
    @OrderBy("startDate")
    private List<RatePeriod> ratePeriods = new ArrayList<>();

    @Column(nullable = false)
    private int minLicenseYears = 2;

    @Column(nullable = false)
    private int minRentalDays = 1;

    @Column(precision = 12, scale = 2)
    private BigDecimal depositAmount;

    @Column(columnDefinition = "text")
    private String rentalConditions;

    @ElementCollection
    @CollectionTable(name = "car_offer_delivery_zones", joinColumns = @JoinColumn(name = "car_offer_id"))
    private Set<DeliveryZone> deliveryZones = new LinkedHashSet<>();
}
