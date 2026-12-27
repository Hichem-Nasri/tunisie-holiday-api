package tn.tunisieholidays.service.billing;

import org.junit.jupiter.api.Test;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.CommissionRate;
import tn.tunisieholidays.domain.CommissionCategory;
import tn.tunisieholidays.domain.HotelType;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.repository.CommissionRateRepository;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommissionServiceTest {

    private final CommissionRateRepository repository = mock(CommissionRateRepository.class);
    private final CommissionService service = new CommissionService(repository, new AppProperties(null, null, null, null,
            new AppProperties.Booking(new BigDecimal("0.07"), null), null, null, null));

    private static CommissionRate rate(CommissionCategory type, String value) {
        CommissionRate rate = new CommissionRate();
        rate.setCategory(type);
        rate.setRate(new BigDecimal(value));
        return rate;
    }

    @Test
    void appliqueLeTauxDeLaCategorie() {
        // Étant donné un taux de 12,5 % pour les voitures
        when(repository.findById(CommissionCategory.CAR)).thenReturn(Optional.of(rate(CommissionCategory.CAR, "0.1250")));

        // Quand on demande le taux d'une réservation de voiture
        BigDecimal result = service.rateFor(CommissionCategory.CAR);

        // Alors c'est le taux de la catégorie qui s'applique
        assertThat(result).isEqualByComparingTo("0.125");
    }

    @Test
    void retombeSurLeTauxParDefautSansReglage() {
        // Étant donné aucune ligne pour les loisirs
        when(repository.findById(CommissionCategory.ACTIVITY)).thenReturn(Optional.empty());

        // Quand on demande le taux des loisirs
        BigDecimal result = service.rateFor(CommissionCategory.ACTIVITY);

        // Alors le taux par défaut de la configuration s'applique
        assertThat(result).isEqualByComparingTo("0.07");
    }

    @Test
    void enregistreUnPourcentageEnTaux() {
        // Étant donné un taux existant pour les hôtels
        CommissionRate hotel = rate(CommissionCategory.HOTEL, "0.07");
        when(repository.findById(CommissionCategory.HOTEL)).thenReturn(Optional.of(hotel));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // Quand l'administrateur règle les hôtels à 10 %
        service.update(Map.of(CommissionCategory.HOTEL, new BigDecimal("10")));

        // Alors le taux stocké vaut 0,10
        verify(repository).save(hotel);
        assertThat(hotel.getRate()).isEqualByComparingTo("0.10");
    }

    @Test
    void classeUneMaisonDHotesDansSaPropreRubrique() {
        // Étant donné une chambre réservée dans un établissement de type maison d'hôtes
        OfferType offre = OfferType.HOTEL;

        // Quand on détermine la rubrique de commission
        CommissionCategory rubrique = CommissionCategory.of(offre, HotelType.DAR);

        // Alors c'est la rubrique des maisons d'hôtes, distincte des hôtels
        assertThat(rubrique).isEqualTo(CommissionCategory.GUEST_HOUSE);
        assertThat(CommissionCategory.of(offre, HotelType.RESORT)).isEqualTo(CommissionCategory.HOTEL);
    }
}
