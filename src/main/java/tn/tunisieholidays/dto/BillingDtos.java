package tn.tunisieholidays.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tn.tunisieholidays.domain.CommissionCategory;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.SubscriptionPayment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class BillingDtos {

    private BillingDtos() {
    }

    /**
     * Réglages visibles par l'administrateur : commissions en pourcentage par catégorie et abonnement.
     */
    public record PlatformSettingsView(Map<CommissionCategory, BigDecimal> commissionPercents, boolean subscriptionEnabled,
                                       BigDecimal subscriptionPrice, String subscriptionCurrency, int subscriptionDays,
                                       boolean onlinePaymentAvailable) {
    }

    public record PlatformSettingsRequest(
            @NotNull Map<CommissionCategory, @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal> commissionPercents,
            boolean subscriptionEnabled,
            @NotNull @DecimalMin("0") @DecimalMax("100000") BigDecimal subscriptionPrice,
            @Min(1) @Max(730) int subscriptionDays) {
    }

    public record SubscriptionPaymentView(Long id, SubscriptionPayment.Method method, BigDecimal amount, String currency,
                                          int days, Instant periodStart, Instant periodEnd, Instant paidAt) {

        public static SubscriptionPaymentView of(SubscriptionPayment p) {
            return new SubscriptionPaymentView(p.getId(), p.getMethod(), p.getAmount(), p.getCurrency(), p.getDays(),
                    p.getPeriodStart(), p.getPeriodEnd(), p.getPaidAt());
        }
    }

    /**
     * Situation d'abonnement d'un partenaire, vue depuis son espace.
     */
    public record SubscriptionView(boolean required, PartnerStatus status, Instant endsAt, boolean active,
                                   BigDecimal price, String currency, int days, boolean onlinePayment,
                                   List<SubscriptionPaymentView> payments) {
    }

    public record CheckoutView(String url) {
    }

    public record GrantRequest(@Min(1) @Max(730) int days, @DecimalMin("0") BigDecimal amount) {
    }
}
