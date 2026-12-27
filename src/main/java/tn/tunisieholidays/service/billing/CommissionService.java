package tn.tunisieholidays.service.billing;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.CommissionRate;
import tn.tunisieholidays.domain.CommissionCategory;
import tn.tunisieholidays.repository.CommissionRateRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;

/**
 * Taux de commission par catégorie d'offres, réglés par l'administrateur.
 */
@Service
@RequiredArgsConstructor
public class CommissionService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CommissionRateRepository repository;
    private final AppProperties properties;

    /**
     * Taux (entre 0 et 1) appliqué à une réservation de la catégorie donnée.
     */
    @Transactional(readOnly = true)
    public BigDecimal rateFor(CommissionCategory type) {
        return repository.findById(type).map(CommissionRate::getRate).orElseGet(this::defaultRate);
    }

    /**
     * Taux de chaque catégorie, en pourcentage.
     */
    @Transactional(readOnly = true)
    public Map<CommissionCategory, BigDecimal> percents() {
        Map<CommissionCategory, BigDecimal> result = new EnumMap<>(CommissionCategory.class);
        for (CommissionCategory type : CommissionCategory.values()) {
            result.put(type, rateFor(type).multiply(HUNDRED).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros());
        }
        return result;
    }

    /**
     * Enregistre les pourcentages fournis ; les catégories absentes gardent leur taux.
     */
    @Transactional
    public void update(Map<CommissionCategory, BigDecimal> percents) {
        percents.forEach((type, percent) -> {
            CommissionRate rate = repository.findById(type).orElseGet(() -> {
                CommissionRate created = new CommissionRate();
                created.setCategory(type);
                return created;
            });
            rate.setRate(percent.divide(HUNDRED, 4, RoundingMode.HALF_UP));
            repository.save(rate);
        });
    }

    private BigDecimal defaultRate() {
        BigDecimal rate = properties.booking() == null ? null : properties.booking().commissionRate();
        return rate == null ? new BigDecimal("0.07") : rate;
    }
}
