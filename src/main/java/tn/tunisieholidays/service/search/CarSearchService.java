package tn.tunisieholidays.service.search;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.CarCategory;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.DeliveryZone;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.Transmission;
import tn.tunisieholidays.dto.SearchDtos.CarResult;
import tn.tunisieholidays.dto.SearchDtos.PickupLocation;
import tn.tunisieholidays.dto.SearchDtos.SearchResponse;
import tn.tunisieholidays.repository.CarOfferRepository;
import tn.tunisieholidays.service.CurrencyService.Converter;
import tn.tunisieholidays.service.CurrencyService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CarSearchService {

    private final CarOfferRepository repository;
    private final CurrencyService currencyService;
    private final CarPricing pricing;

    public record Criteria(String pickupCode, LocalDateTime pickupAt, LocalDateTime dropoffAt, int driverAge,
                           String currency, Set<CarCategory> categories, Transmission transmission,
                           boolean freeCancellationOnly, BigDecimal maxPricePerDay) {
    }

    @Transactional(readOnly = true)
    public List<PickupLocation> locations() {
        Map<String, PickupLocation> byCode = new LinkedHashMap<>();
        java.util.stream.Stream.concat(repository.findPickupLocations(PartnerStatus.ACTIVE).stream(),
                        repository.findDeliveryLocations(PartnerStatus.ACTIVE).stream())
                .forEach(row -> byCode.putIfAbsent(((String) row[0]).toUpperCase(Locale.ROOT),
                        new PickupLocation(((String) row[0]).toUpperCase(Locale.ROOT), (String) row[1])));
        return byCode.values().stream()
                .sorted(Comparator.comparing(PickupLocation::label, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public SearchResponse<CarResult> search(Criteria c) {
        if (c.pickupCode() == null || c.pickupCode().isBlank()) {
            throw ApiException.badRequest("Le lieu de prise en charge est obligatoire");
        }
        if (c.driverAge() < 18 || c.driverAge() > 99) {
            throw ApiException.badRequest("Âge du conducteur invalide");
        }
        int days = Stays.rentalDays(c.pickupAt(), c.dropoffAt());
        Converter converter = currencyService.converter(c.currency());
        List<CarResult> results = repository.findActiveByPickup(c.pickupCode().trim(), PartnerStatus.ACTIVE).stream()
                .filter(o -> o.getMinDriverAge() <= c.driverAge())
                .filter(o -> o.getMinRentalDays() <= days)
                .filter(o -> c.categories() == null || c.categories().isEmpty() || c.categories().contains(o.getCategory()))
                .filter(o -> c.transmission() == null || c.transmission() == o.getTransmission())
                .filter(o -> !c.freeCancellationOnly() || o.isFreeCancellation())
                .map(o -> toResult(o, c.pickupCode().trim(), c.pickupAt().toLocalDate(), days, converter))
                .filter(r -> c.maxPricePerDay() == null || r.pricePerDay().compareTo(c.maxPricePerDay()) <= 0)
                .sorted(Comparator.comparing(CarResult::totalPrice))
                .toList();
        return new SearchResponse<>(results, results.size(), converter.target(), null, days, List.of("PARTNERS"));
    }

    private CarResult toResult(CarOffer o, String searchedCode, LocalDate firstDay, int days, Converter converter) {
        BigDecimal total = converter.convert(pricing.total(o, firstDay, days), o.getCurrency());
        BigDecimal perDay = total.divide(BigDecimal.valueOf(days), 2, RoundingMode.HALF_UP);
        var agency = o.getAgency();
        boolean delivered = !o.getPickupCode().equalsIgnoreCase(searchedCode);
        String pickupLabel = delivered
                ? o.getDeliveryZones().stream().filter(z -> z.getCode().equalsIgnoreCase(searchedCode))
                .map(DeliveryZone::getLabel).findFirst().orElse(o.getPickupLabel())
                : o.getPickupLabel();
        List<String> zones = o.getDeliveryZones().stream().map(DeliveryZone::getLabel).toList();
        return new CarResult(o.getId(), o.getPartner().getName(), o.getCategory(), o.getModel(), o.getSeats(),
                o.getDoors(), o.getBags(), o.getTransmission(), o.isAirConditioning(), o.isUnlimitedMileage(),
                o.isFreeCancellation(), o.getMinDriverAge(), o.getImageUrl(), pickupLabel,
                agency == null ? null : agency.getName(),
                agency == null ? null : agency.getAddress(),
                agency == null ? null : agency.getOpeningHours(),
                perDay, total, converter.target(), "/reserver/CAR/" + o.getId(),
                o.getMinLicenseYears(), o.getMinRentalDays(),
                o.getDepositAmount() == null ? null : converter.convert(o.getDepositAmount(), o.getCurrency()),
                o.getRentalConditions(), zones, delivered, o.getPriceHighSeason() != null);
    }
}
