package tn.tunisieholidays.service.partner;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.DeliveryZone;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.domain.PartnerType;
import tn.tunisieholidays.domain.RatePeriod;
import tn.tunisieholidays.domain.RentalAgency;
import tn.tunisieholidays.dto.HotelDtos.RatePeriodDto;
import tn.tunisieholidays.dto.OfferDtos.CarOfferRequest;
import tn.tunisieholidays.dto.OfferDtos.CarOfferView;
import tn.tunisieholidays.dto.OfferDtos.DeliveryZoneDto;
import tn.tunisieholidays.repository.CarOfferRepository;
import tn.tunisieholidays.repository.RentalAgencyRepository;
import tn.tunisieholidays.service.search.RatePricing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class CarOfferHandler implements OfferHandler<CarOffer, CarOfferRequest> {

    private final CarOfferRepository repository;
    private final RentalAgencyRepository agencyRepository;

    public OfferType type() {
        return OfferType.CAR;
    }

    public Set<PartnerType> allowedPartnerTypes() {
        return Set.of(PartnerType.CAR_RENTAL, PartnerType.AGENCY);
    }

    public Class<CarOfferRequest> requestType() {
        return CarOfferRequest.class;
    }

    public JpaRepository<CarOffer, Long> repository() {
        return repository;
    }

    public List<CarOffer> findByPartner(Long partnerId) {
        return repository.findByPartnerIdOrderByCreatedAtDesc(partnerId);
    }

    public CarOffer newEntity() {
        return new CarOffer();
    }

    public void apply(CarOffer e, CarOfferRequest r) {
        if (r.agencyId() != null) {
            RentalAgency agency = agencyRepository.findOwned(r.agencyId(), e.getPartner().getId())
                    .orElseThrow(() -> ApiException.badRequest("Agence introuvable"));
            e.setAgency(agency);
            e.setPickupCode(agency.getLocationCode());
            e.setPickupLabel(agency.getLocationLabel());
        } else {
            if (r.pickupCode() == null || r.pickupCode().isBlank() || r.pickupLabel() == null || r.pickupLabel().isBlank()) {
                throw ApiException.badRequest("Choisissez l'agence de prise en charge du véhicule");
            }
            e.setAgency(null);
            e.setPickupCode(r.pickupCode());
            e.setPickupLabel(r.pickupLabel());
        }
        e.setCategory(r.category());
        e.setModel(r.model());
        e.setSeats(r.seats());
        e.setDoors(r.doors());
        e.setBags(r.bags());
        e.setTransmission(r.transmission());
        e.setAirConditioning(r.airConditioning());
        e.setUnlimitedMileage(r.unlimitedMileage());
        e.setFreeCancellation(r.freeCancellation());
        e.setMinDriverAge(r.minDriverAge());
        e.setImageUrl(r.imageUrl());
        e.setFleetSize(r.fleetSize() == null ? 1 : r.fleetSize());
        List<RatePeriod> periods = RatePricing.validate(r.ratePeriods() == null ? List.of()
                : r.ratePeriods().stream().map(RatePeriodDto::toEntity).toList());
        e.getRatePeriods().clear();
        e.getRatePeriods().addAll(periods);
        e.setMinLicenseYears(r.minLicenseYears() == null ? 2 : r.minLicenseYears());
        e.setMinRentalDays(r.minRentalDays() == null ? 1 : r.minRentalDays());
        e.setDepositAmount(r.depositAmount());
        e.setRentalConditions(r.rentalConditions() == null || r.rentalConditions().isBlank()
                ? null : r.rentalConditions().trim());
        Map<String, DeliveryZone> zones = new LinkedHashMap<>();
        if (r.deliveryZones() != null) {
            for (DeliveryZoneDto z : r.deliveryZones()) {
                String code = z.code().trim().toUpperCase(Locale.ROOT);
                if (!code.equalsIgnoreCase(e.getPickupCode())) {
                    zones.putIfAbsent(code, new DeliveryZone(code, z.label().trim()));
                }
            }
        }
        e.getDeliveryZones().clear();
        e.getDeliveryZones().addAll(zones.values());
    }

    public Object toView(CarOffer e, long clicks) {
        return new CarOfferView(e.getId(), e.isActive(), clicks,
                e.getAgency() == null ? null : e.getAgency().getId(),
                e.getAgency() == null ? null : e.getAgency().getName(),
                e.getPickupCode(), e.getPickupLabel(),
                e.getCategory(), e.getModel(), e.getSeats(), e.getDoors(), e.getBags(), e.getTransmission(),
                e.isAirConditioning(), e.isUnlimitedMileage(), e.isFreeCancellation(), e.getMinDriverAge(),
                e.getImageUrl(), e.getPrice(), e.getCurrency(), e.getDeeplinkUrl(), e.getFleetSize(),
                e.getRatePeriods().stream().map(RatePeriodDto::of).toList(),
                e.getMinLicenseYears(), e.getMinRentalDays(), e.getDepositAmount(), e.getRentalConditions(),
                e.getDeliveryZones().stream().map(z -> new DeliveryZoneDto(z.getCode(), z.getLabel())).toList());
    }
}
