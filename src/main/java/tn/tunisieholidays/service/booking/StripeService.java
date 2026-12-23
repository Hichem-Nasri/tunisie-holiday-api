package tn.tunisieholidays.service.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.config.AppProperties;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Client minimal de l'API Stripe : sessions Checkout, lecture de session, remboursements et vérification
 * de la signature des webhooks.
 */
@Slf4j
@Service
public class StripeService {

    private static final long SIGNATURE_TOLERANCE_SECONDS = 300;

    private final AppProperties.Stripe settings;
    private final ObjectMapper objectMapper;
    private final RestClient client;

    public StripeService(AppProperties properties, ObjectMapper objectMapper) {
        this.settings = properties.stripe();
        this.objectMapper = objectMapper;
        this.client = RestClient.builder().baseUrl("https://api.stripe.com/v1").build();
    }

    public boolean enabled() {
        return settings != null && settings.enabled();
    }

    public String currency() {
        return settings == null || settings.currency() == null || settings.currency().isBlank()
                ? "EUR" : settings.currency().toUpperCase(Locale.ROOT);
    }

    /**
     * Session Checkout créée chez Stripe : identifiant et URL de paiement à ouvrir par le client.
     */
    public record CheckoutSession(String id, String url) {
    }

    /**
     * Crée une session de paiement par carte pour une réservation.
     */
    public CheckoutSession createCheckout(String reference, String label, BigDecimal amount, String customerEmail,
                                          String successUrl, String cancelUrl) {
        requireEnabled();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "payment");
        form.add("success_url", successUrl);
        form.add("cancel_url", cancelUrl);
        form.add("customer_email", customerEmail);
        form.add("client_reference_id", reference);
        form.add("locale", "fr");
        form.add("line_items[0][quantity]", "1");
        form.add("line_items[0][price_data][currency]", currency().toLowerCase(Locale.ROOT));
        form.add("line_items[0][price_data][unit_amount]", String.valueOf(toMinorUnits(amount)));
        form.add("line_items[0][price_data][product_data][name]", truncate("Réservation " + reference + " — " + label, 250));
        form.add("metadata[reference]", reference);
        form.add("payment_intent_data[metadata][reference]", reference);
        JsonNode session = post("/checkout/sessions", form);
        return new CheckoutSession(session.path("id").asText(), session.path("url").asText());
    }

    /**
     * Crée une session de paiement par carte pour une période d'abonnement d'un partenaire.
     */
    public CheckoutSession createSubscriptionCheckout(Long partnerId, String label, BigDecimal amount, String email,
                                                      String successUrl, String cancelUrl) {
        requireEnabled();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "payment");
        form.add("success_url", successUrl);
        form.add("cancel_url", cancelUrl);
        form.add("customer_email", email);
        form.add("client_reference_id", "partner-" + partnerId);
        form.add("locale", "fr");
        form.add("line_items[0][quantity]", "1");
        form.add("line_items[0][price_data][currency]", currency().toLowerCase(Locale.ROOT));
        form.add("line_items[0][price_data][unit_amount]", String.valueOf(toMinorUnits(amount)));
        form.add("line_items[0][price_data][product_data][name]", truncate(label, 250));
        form.add("metadata[kind]", "subscription");
        form.add("metadata[partner_id]", String.valueOf(partnerId));
        JsonNode session = post("/checkout/sessions", form);
        return new CheckoutSession(session.path("id").asText(), session.path("url").asText());
    }

    /**
     * Lit une session Checkout pour savoir si elle a été payée, sans attendre le webhook.
     */
    public JsonNode retrieveSession(String sessionId) {
        requireEnabled();
        try {
            String body = client.get()
                    .uri("/checkout/sessions/{id}", sessionId)
                    .header("Authorization", "Bearer " + settings.secretKey())
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(body);
        } catch (Exception ex) {
            log.warn("Lecture de la session Stripe {} impossible : {}", sessionId, ex.getMessage());
            return null;
        }
    }

    /**
     * Rembourse intégralement un paiement.
     */
    public void refund(String paymentIntent) {
        requireEnabled();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("payment_intent", paymentIntent);
        post("/refunds", form);
    }

    /**
     * Vérifie l'en-tête Stripe-Signature d'un webhook et renvoie l'événement décodé.
     */
    public JsonNode verifyWebhook(String payload, String signatureHeader) {
        if (settings == null || settings.webhookSecret() == null || settings.webhookSecret().isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Webhook Stripe non configuré");
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw ApiException.badRequest("Signature Stripe absente");
        }
        String timestamp = null;
        java.util.List<String> signatures = new java.util.ArrayList<>();
        for (String part : signatureHeader.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            if (kv[0].equals("t")) {
                timestamp = kv[1];
            } else if (kv[0].equals("v1")) {
                signatures.add(kv[1]);
            }
        }
        if (timestamp == null || signatures.isEmpty()) {
            throw ApiException.badRequest("Signature Stripe invalide");
        }
        long age = Math.abs(Instant.now().getEpochSecond() - Long.parseLong(timestamp));
        if (age > SIGNATURE_TOLERANCE_SECONDS) {
            throw ApiException.badRequest("Signature Stripe expirée");
        }
        byte[] expected = hmac(settings.webhookSecret(), timestamp + "." + payload);
        boolean valid = signatures.stream()
                .anyMatch(s -> MessageDigest.isEqual(expected, HexFormat.of().parseHex(s)));
        if (!valid) {
            throw ApiException.badRequest("Signature Stripe invalide");
        }
        try {
            return objectMapper.readTree(payload);
        } catch (Exception ex) {
            throw ApiException.badRequest("Événement Stripe illisible");
        }
    }

    private JsonNode post(String path, MultiValueMap<String, String> form) {
        try {
            String body = client.post()
                    .uri(path)
                    .header("Authorization", "Bearer " + settings.secretKey())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(body);
        } catch (RestClientException ex) {
            log.error("Appel Stripe {} en échec : {}", path, ex.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Le paiement en ligne est momentanément indisponible");
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Réponse Stripe illisible");
        }
    }

    private void requireEnabled() {
        if (!enabled()) {
            throw ApiException.badRequest("Le paiement en ligne n'est pas encore activé");
        }
    }

    private long toMinorUnits(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static byte[] hmac(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
