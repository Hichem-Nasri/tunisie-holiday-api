package tn.tunisieholidays.service.search;

import org.springframework.stereotype.Component;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.CarOffer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.MonthDay;

/**
 * Calcule le prix d'une location de voiture jour par jour, en appliquant le tarif haute saison (été)
 * sur les journées comprises dans la période configurée et le tarif basse saison (hiver) sur les autres.
 */
@Component
public class CarPricing {

    private final MonthDay highSeasonStart;
    private final MonthDay highSeasonEnd;

    public CarPricing(AppProperties properties) {
        AppProperties.Booking booking = properties.booking();
        this.highSeasonStart = parse(booking == null ? null : booking.highSeasonStart(), MonthDay.of(6, 1));
        this.highSeasonEnd = parse(booking == null ? null : booking.highSeasonEnd(), MonthDay.of(9, 30));
    }

    /**
     * Montant total, dans la devise de l'offre, pour {@code days} journées à partir de {@code firstDay}.
     */
    public BigDecimal total(CarOffer offer, LocalDate firstDay, int days) {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < days; i++) {
            total = total.add(dailyPrice(offer, firstDay.plusDays(i)));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Tarif journalier applicable à une date donnée.
     */
    public BigDecimal dailyPrice(CarOffer offer, LocalDate day) {
        if (offer.getPriceHighSeason() != null && isHighSeason(day)) {
            return offer.getPriceHighSeason();
        }
        return offer.getPrice();
    }

    public boolean isHighSeason(LocalDate day) {
        MonthDay md = MonthDay.from(day);
        if (!highSeasonStart.isAfter(highSeasonEnd)) {
            return !md.isBefore(highSeasonStart) && !md.isAfter(highSeasonEnd);
        }
        return !md.isBefore(highSeasonStart) || !md.isAfter(highSeasonEnd);
    }

    public MonthDay highSeasonStart() {
        return highSeasonStart;
    }

    public MonthDay highSeasonEnd() {
        return highSeasonEnd;
    }

    private static MonthDay parse(String value, MonthDay fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return MonthDay.parse("--" + value.trim());
    }
}
