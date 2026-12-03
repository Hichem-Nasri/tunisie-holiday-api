package tn.tunisieholidays.service.search;

import org.junit.jupiter.api.Test;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.CarOffer;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CarPricingTest {

    private final CarPricing pricing = new CarPricing(new AppProperties(null, null, null, null,
            new AppProperties.Booking(new BigDecimal("0.07"), "https://tunisie-holidays.com", "06-01", "09-30"),
            null, null));

    private CarOffer offer(String winter, String summer) {
        CarOffer offer = new CarOffer();
        offer.setPrice(new BigDecimal(winter));
        offer.setPriceHighSeason(summer == null ? null : new BigDecimal(summer));
        return offer;
    }

    @Test
    void appliqueLeTarifHiverHorsSaison() {
        // Étant donné une voiture à 90 DT l'hiver et 130 DT l'été
        CarOffer offer = offer("90", "130");

        // Quand on la loue 3 jours en janvier
        BigDecimal total = pricing.total(offer, LocalDate.of(2027, 1, 10), 3);

        // Alors seul le tarif hiver s'applique
        assertThat(total).isEqualByComparingTo("270.00");
    }

    @Test
    void appliqueLeTarifEteEnHauteSaison() {
        // Étant donné une voiture à 90 DT l'hiver et 130 DT l'été
        CarOffer offer = offer("90", "130");

        // Quand on la loue 2 jours en juillet
        BigDecimal total = pricing.total(offer, LocalDate.of(2027, 7, 14), 2);

        // Alors le tarif été s'applique chaque jour
        assertThat(total).isEqualByComparingTo("260.00");
    }

    @Test
    void combineLesDeuxTarifsAChevalSurLaSaison() {
        // Étant donné une voiture à 90 DT l'hiver et 130 DT l'été
        CarOffer offer = offer("90", "130");

        // Quand la location commence le 30 mai pour 4 jours
        BigDecimal total = pricing.total(offer, LocalDate.of(2027, 5, 30), 4);

        // Alors 2 jours sont au tarif hiver et 2 jours au tarif été
        assertThat(total).isEqualByComparingTo("440.00");
    }

    @Test
    void gardeLeTarifUniqueSansTarifEte() {
        // Étant donné une voiture sans tarif été renseigné
        CarOffer offer = offer("100", null);

        // Quand on la loue 2 jours en août
        BigDecimal total = pricing.total(offer, LocalDate.of(2027, 8, 1), 2);

        // Alors le tarif de base s'applique
        assertThat(total).isEqualByComparingTo("200.00");
    }
}
