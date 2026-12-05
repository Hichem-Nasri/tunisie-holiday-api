package tn.tunisieholidays.service.search;

import org.junit.jupiter.api.Test;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.RatePeriod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RatePricingTest {

    private static final BigDecimal BASE = new BigDecimal("80");

    private static RatePeriod period(String name, String start, String end, String price) {
        return new RatePeriod(name, LocalDate.parse(start), LocalDate.parse(end), new BigDecimal(price));
    }

    private final List<RatePeriod> year = List.of(
            period("Basse saison", "2027-01-01", "2027-03-31", "90"),
            period("Moyenne saison", "2027-04-01", "2027-06-30", "110"),
            period("Haute saison", "2027-07-01", "2027-08-31", "150"),
            period("Basse saison", "2027-09-01", "2027-12-31", "90"));

    @Test
    void appliqueLeTarifDeLaPeriodeDuJour() {
        // Étant donné quatre périodes sur l'année
        // Quand on loue 3 jours en août
        BigDecimal total = RatePricing.total(BASE, year, LocalDate.of(2027, 8, 10), 3);

        // Alors le tarif haute saison s'applique chaque jour
        assertThat(total).isEqualByComparingTo("450.00");
    }

    @Test
    void combineLesTarifsAChevalSurDeuxPeriodes() {
        // Étant donné quatre périodes sur l'année
        // Quand la location commence le 30 juin pour 3 jours
        BigDecimal total = RatePricing.total(BASE, year, LocalDate.of(2027, 6, 30), 3);

        // Alors 1 jour est en moyenne saison et 2 jours en haute saison
        assertThat(total).isEqualByComparingTo("410.00");
    }

    @Test
    void appliqueLePrixDeBaseHorsPeriode() {
        // Étant donné des périodes couvrant seulement 2027
        // Quand on loue 2 jours en 2028
        BigDecimal total = RatePricing.total(BASE, year, LocalDate.of(2028, 2, 1), 2);

        // Alors le prix de base s'applique
        assertThat(total).isEqualByComparingTo("160.00");
    }

    @Test
    void refuseDesPeriodesQuiSeChevauchent() {
        // Étant donné deux périodes qui partagent le 30 juin
        List<RatePeriod> periods = List.of(
                period("Moyenne saison", "2027-04-01", "2027-06-30", "110"),
                period("Haute saison", "2027-06-30", "2027-08-31", "150"));

        // Quand on les valide
        // Alors le chevauchement est refusé
        assertThatThrownBy(() -> RatePricing.validate(periods))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("se chevauchent");
    }

    @Test
    void refuseUnePeriodeQuiFinitAvantDeCommencer() {
        // Étant donné une période inversée
        List<RatePeriod> periods = List.of(period("Haute saison", "2027-08-31", "2027-07-01", "150"));

        // Quand on la valide
        // Alors elle est refusée
        assertThatThrownBy(() -> RatePricing.validate(periods)).isInstanceOf(ApiException.class);
    }

    @Test
    void trieLesPeriodesValides() {
        // Étant donné des périodes saisies dans le désordre
        List<RatePeriod> periods = List.of(year.get(2), year.get(0), year.get(1));

        // Quand on les valide
        List<RatePeriod> sorted = RatePricing.validate(periods);

        // Alors elles sont rangées par date de début
        assertThat(sorted).extracting(RatePeriod::getName)
                .containsExactly("Basse saison", "Moyenne saison", "Haute saison");
    }
}
