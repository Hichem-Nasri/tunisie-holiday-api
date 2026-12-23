package tn.tunisieholidays.service.billing;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.Partner;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.PlatformSettings;
import tn.tunisieholidays.domain.SubscriptionPayment;
import tn.tunisieholidays.dto.BillingDtos.CheckoutView;
import tn.tunisieholidays.dto.BillingDtos.PlatformSettingsRequest;
import tn.tunisieholidays.dto.BillingDtos.PlatformSettingsView;
import tn.tunisieholidays.dto.BillingDtos.SubscriptionPaymentView;
import tn.tunisieholidays.dto.BillingDtos.SubscriptionView;
import tn.tunisieholidays.repository.PartnerRepository;
import tn.tunisieholidays.repository.PlatformSettingsRepository;
import tn.tunisieholidays.repository.SubscriptionPaymentRepository;
import tn.tunisieholidays.security.AuthPrincipal;
import tn.tunisieholidays.service.booking.StripeService;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Abonnement payant des partenaires : un compte validé par l'administrateur n'est publié qu'une fois
 * l'abonnement payé, puis repasse en attente de paiement à l'échéance.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private final PlatformSettingsRepository settingsRepository;
    private final SubscriptionPaymentRepository paymentRepository;
    private final PartnerRepository partnerRepository;
    private final CommissionService commissionService;
    private final StripeService stripe;
    private final AppProperties properties;

    @Transactional(readOnly = true)
    public PlatformSettingsView settingsView() {
        PlatformSettings s = settings();
        return new PlatformSettingsView(commissionService.percents(), s.isSubscriptionEnabled(), s.getSubscriptionPrice(),
                stripe.currency(), s.getSubscriptionDays(), stripe.enabled());
    }

    /**
     * Met à jour commissions et abonnement. Désactiver l'abonnement publie les comptes qui attendaient leur paiement.
     */
    @Transactional
    public PlatformSettingsView updateSettings(PlatformSettingsRequest request) {
        commissionService.update(request.commissionPercents());
        PlatformSettings s = settings();
        s.setSubscriptionEnabled(request.subscriptionEnabled());
        s.setSubscriptionPrice(request.subscriptionPrice());
        s.setSubscriptionDays(request.subscriptionDays());
        settingsRepository.save(s);
        if (!s.isSubscriptionEnabled()) {
            partnerRepository.findByStatusOrderByCreatedAtDesc(PartnerStatus.VALIDATED)
                    .forEach(p -> p.setStatus(PartnerStatus.ACTIVE));
        }
        return settingsView();
    }

    /**
     * Statut à donner à un partenaire que l'administrateur active : publié directement si l'abonnement
     * n'est pas exigé ou déjà payé, sinon validé en attente de paiement.
     */
    @Transactional(readOnly = true)
    public PartnerStatus statusOnActivation(Partner partner) {
        if (!settings().isSubscriptionEnabled() || isPaidUp(partner)) {
            return PartnerStatus.ACTIVE;
        }
        return PartnerStatus.VALIDATED;
    }

    @Transactional(readOnly = true)
    public SubscriptionView view(AuthPrincipal principal) {
        Partner partner = partner(principal);
        PlatformSettings s = settings();
        return new SubscriptionView(s.isSubscriptionEnabled(), partner.getStatus(), partner.getSubscriptionEndsAt(),
                isPaidUp(partner), s.getSubscriptionPrice(), stripe.currency(), s.getSubscriptionDays(), stripe.enabled(),
                paymentRepository.findByPartnerIdAndStatusOrderByPaidAtDesc(partner.getId(), SubscriptionPayment.Status.PAID)
                        .stream().map(SubscriptionPaymentView::of).toList());
    }

    /**
     * Ouvre un paiement Stripe pour une période d'abonnement.
     */
    @Transactional
    public CheckoutView checkout(AuthPrincipal principal) {
        Partner partner = partner(principal);
        PlatformSettings s = settings();
        if (!s.isSubscriptionEnabled()) {
            throw ApiException.badRequest("Aucun abonnement n'est demandé pour le moment");
        }
        if (partner.getStatus() != PartnerStatus.VALIDATED && partner.getStatus() != PartnerStatus.ACTIVE) {
            throw ApiException.badRequest("Votre compte doit d'abord être validé par notre équipe");
        }
        if (s.getSubscriptionPrice().signum() <= 0) {
            throw ApiException.badRequest("L'abonnement est gratuit, contactez notre équipe pour l'activer");
        }
        String base = publicUrl() + "/partenaire/abonnement";
        StripeService.CheckoutSession session = stripe.createSubscriptionCheckout(partner.getId(),
                "Abonnement Tunisie-Holidays — " + s.getSubscriptionDays() + " jours — " + partner.getName(),
                s.getSubscriptionPrice(), partner.getEmail(),
                base + "?session={CHECKOUT_SESSION_ID}", base + "?annule=1");
        SubscriptionPayment payment = new SubscriptionPayment();
        payment.setPartner(partner);
        payment.setMethod(SubscriptionPayment.Method.ONLINE);
        payment.setStatus(SubscriptionPayment.Status.PENDING);
        payment.setAmount(s.getSubscriptionPrice());
        payment.setCurrency(stripe.currency());
        payment.setDays(s.getSubscriptionDays());
        payment.setStripeSessionId(session.id());
        paymentRepository.save(payment);
        return new CheckoutView(session.url());
    }

    /**
     * Vérifie auprès de Stripe une session de retour de paiement, sans attendre le webhook.
     */
    @Transactional
    public SubscriptionView confirm(AuthPrincipal principal, String sessionId) {
        Partner partner = partner(principal);
        paymentRepository.lockBySession(sessionId)
                .filter(p -> p.getPartner().getId().equals(partner.getId()))
                .ifPresent(p -> {
                    JsonNode session = stripe.retrieveSession(sessionId);
                    if (session != null && "paid".equals(session.path("payment_status").asText())) {
                        markPaid(p);
                    }
                });
        return view(principal);
    }

    /**
     * Traite une session Checkout payée reçue par webhook. Renvoie faux si elle ne concerne pas un abonnement.
     */
    @Transactional
    public boolean handlePaidSession(JsonNode session) {
        if (!"subscription".equals(session.path("metadata").path("kind").asText())) {
            return false;
        }
        String sessionId = session.path("id").asText();
        paymentRepository.lockBySession(sessionId).ifPresentOrElse(this::markPaid,
                () -> log.warn("Session Stripe d'abonnement {} inconnue", sessionId));
        return true;
    }

    /**
     * Ajoute des jours d'abonnement à un partenaire, payés hors ligne ou offerts.
     */
    @Transactional
    public Partner grant(Long partnerId, int days, BigDecimal amount) {
        Partner partner = partnerRepository.lockById(partnerId)
                .orElseThrow(() -> ApiException.notFound("Partenaire introuvable"));
        if (partner.getStatus() == PartnerStatus.PENDING) {
            throw ApiException.badRequest("Validez d'abord ce compte");
        }
        SubscriptionPayment payment = new SubscriptionPayment();
        payment.setPartner(partner);
        payment.setMethod(SubscriptionPayment.Method.MANUAL);
        payment.setStatus(SubscriptionPayment.Status.PENDING);
        payment.setAmount(amount == null ? BigDecimal.ZERO : amount);
        payment.setCurrency(stripe.currency());
        payment.setDays(days);
        paymentRepository.save(payment);
        extend(partner, payment);
        return partner;
    }

    /**
     * Repasse en attente de paiement les comptes dont l'abonnement est arrivé à échéance.
     */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT2M")
    @Transactional
    public void expire() {
        if (!settings().isSubscriptionEnabled()) {
            return;
        }
        partnerRepository.findByStatusAndSubscriptionEndsAtBefore(PartnerStatus.ACTIVE, Instant.now())
                .forEach(p -> {
                    p.setStatus(PartnerStatus.VALIDATED);
                    log.info("Abonnement échu pour le partenaire {}", p.getId());
                });
    }

    private void markPaid(SubscriptionPayment payment) {
        if (payment.getStatus() == SubscriptionPayment.Status.PAID) {
            return;
        }
        Partner partner = partnerRepository.lockById(payment.getPartner().getId()).orElseThrow();
        extend(partner, payment);
    }

    private void extend(Partner partner, SubscriptionPayment payment) {
        Instant now = Instant.now();
        Instant start = partner.getSubscriptionEndsAt() != null && partner.getSubscriptionEndsAt().isAfter(now)
                ? partner.getSubscriptionEndsAt() : now;
        Instant end = start.plus(Duration.ofDays(payment.getDays()));
        payment.setStatus(SubscriptionPayment.Status.PAID);
        payment.setPaidAt(now);
        payment.setPeriodStart(start);
        payment.setPeriodEnd(end);
        partner.setSubscriptionEndsAt(end);
        if (partner.getStatus() == PartnerStatus.VALIDATED) {
            partner.setStatus(PartnerStatus.ACTIVE);
        }
    }

    private boolean isPaidUp(Partner partner) {
        return partner.getSubscriptionEndsAt() != null && partner.getSubscriptionEndsAt().isAfter(Instant.now());
    }

    private PlatformSettings settings() {
        return settingsRepository.findById(PlatformSettings.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Réglages de la plateforme absents"));
    }

    private Partner partner(AuthPrincipal principal) {
        if (principal == null || principal.partnerId() == null) {
            throw ApiException.forbidden("Réservé aux partenaires");
        }
        return partnerRepository.findById(principal.partnerId())
                .orElseThrow(() -> ApiException.notFound("Partenaire introuvable"));
    }

    private String publicUrl() {
        String url = properties.booking() == null ? null : properties.booking().publicUrl();
        return url == null ? "" : url.replaceAll("/+$", "");
    }
}
