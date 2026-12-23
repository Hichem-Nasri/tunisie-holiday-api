package tn.tunisieholidays.service.billing;

import org.junit.jupiter.api.Test;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.CommissionRate;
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

    private static CommissionRate rate(OfferType type, String value) {
        CommissionRate rate = new CommissionRate();
        rate.setOfferType(type);
        rate.setRate(new BigDecimal(value));
        return rate;
    }

    @Test
    void appliqueLeTauxDeLaCategorie() {
        // Étant donné un taux de 12,5 % pour les voitures
        when(repository.findById(OfferType.CAR)).thenReturn(Optional.of(rate(OfferType.CAR, "0.1250")));

        // Quand on demande le taux d'une réservation de voiture
        BigDecimal result = service.rateFor(OfferType.CAR);

        // Alors c'est le taux de la catégorie qui s'applique
        assertThat(result).isEqualByComparingTo("0.125");
    }

    @Test
    void retombeSurLeTauxParDefautSansReglage() {
        // Étant donné aucune ligne pour les loisirs
        when(repository.findById(OfferType.ACTIVITY)).thenReturn(Optional.empty());

        // Quand on demande le taux des loisirs
        BigDecimal result = service.rateFor(OfferType.ACTIVITY);

        // Alors le taux par défaut de la configuration s'applique
        assertThat(result).isEqualByComparingTo("0.07");
    }

    @Test
    void enregistreUnPourcentageEnTaux() {
        // Étant donné un taux existant pour les hôtels
        CommissionRate hotel = rate(OfferType.HOTEL, "0.07");
        when(repository.findById(OfferType.HOTEL)).thenReturn(Optional.of(hotel));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // Quand l'administrateur règle les hôtels à 10 %
        service.update(Map.of(OfferType.HOTEL, new BigDecimal("10")));

        // Alors le taux stocké vaut 0,10
        verify(repository).save(hotel);
        assertThat(hotel.getRate()).isEqualByComparingTo("0.10");
    }
}
