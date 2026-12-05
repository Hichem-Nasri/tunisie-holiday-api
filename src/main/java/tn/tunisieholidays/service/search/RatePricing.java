package tn.tunisieholidays.service.search;

import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.RatePeriod;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Calcul et contrôle des tarifs par périodes : chaque jour (ou nuit) est facturé au prix de la période qui le couvre,
 * ou au prix de base en dehors de toute période.
 */
public final class RatePricing {

    public static final int MAX_PERIODS = 60;

    private RatePricing() {
    }

    /**
     * Prix d'une journée ou d'une nuit donnée.
     */
    public static BigDecimal dailyPrice(BigDecimal basePrice, List<RatePeriod> periods, LocalDate day) {
        for (RatePeriod p : periods) {
            if (p.covers(day)) {
                return p.getPrice();
            }
        }
        return basePrice;
    }

    /**
     * Montant total pour {@code units} journées ou nuits consécutives à partir de {@code firstDay}.
     */
    public static BigDecimal total(BigDecimal basePrice, List<RatePeriod> periods, LocalDate firstDay, int units) {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < units; i++) {
            total = total.add(dailyPrice(basePrice, periods, firstDay.plusDays(i)));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Vérifie la cohérence des périodes (dates, prix, noms, absence de chevauchement) et les renvoie triées.
     *
     * @throws ApiException si une période est incohérente
     */
    public static List<RatePeriod> validate(List<RatePeriod> periods) {
        if (periods == null || periods.isEmpty()) {
            return List.of();
        }
        if (periods.size() > MAX_PERIODS) {
            throw ApiException.badRequest("Au maximum " + MAX_PERIODS + " périodes tarifaires");
        }
        List<RatePeriod> sorted = new ArrayList<>(periods);
        sorted.sort(Comparator.comparing(RatePeriod::getStartDate));
        for (RatePeriod p : sorted) {
            if (p.getName() == null || p.getName().isBlank()) {
                throw ApiException.badRequest("Chaque période doit avoir un nom (ex. haute saison)");
            }
            if (p.getStartDate() == null || p.getEndDate() == null) {
                throw ApiException.badRequest("La période « " + p.getName() + " » doit avoir une date de début et de fin");
            }
            if (p.getEndDate().isBefore(p.getStartDate())) {
                throw ApiException.badRequest("La période « " + p.getName() + " » se termine avant de commencer");
            }
            if (p.getPrice() == null || p.getPrice().signum() <= 0) {
                throw ApiException.badRequest("La période « " + p.getName() + " » doit avoir un tarif positif");
            }
        }
        for (int i = 1; i < sorted.size(); i++) {
            RatePeriod prev = sorted.get(i - 1);
            RatePeriod cur = sorted.get(i);
            if (!cur.getStartDate().isAfter(prev.getEndDate())) {
                throw ApiException.badRequest("Les périodes « " + prev.getName() + " » et « " + cur.getName()
                        + " » se chevauchent (" + fmt(cur.getStartDate()) + " – " + fmt(prev.getEndDate()) + ")");
            }
        }
        return sorted.stream()
                .map(p -> new RatePeriod(p.getName().trim(), p.getStartDate(), p.getEndDate(),
                        p.getPrice().setScale(2, RoundingMode.HALF_UP)))
                .toList();
    }

    private static String fmt(LocalDate d) {
        return String.format(Locale.ROOT, "%02d/%02d/%d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }
}
