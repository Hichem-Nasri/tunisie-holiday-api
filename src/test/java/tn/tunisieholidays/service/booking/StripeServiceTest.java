package tn.tunisieholidays.service.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.config.AppProperties;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeServiceTest {

    private static final String SECRET = "whsec_test";

    private final StripeService stripe = new StripeService(new AppProperties(null, null, null, null, null,
            new AppProperties.Stripe("sk_test_x", SECRET, "EUR"), null, null), new ObjectMapper());

    private static String sign(String payload, long timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
        return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
    }

    @Test
    void accepteUnWebhookCorrectementSigne() throws Exception {
        // Étant donné un événement signé avec le secret du webhook
        String payload = "{\"type\":\"checkout.session.completed\"}";
        String header = sign(payload, Instant.now().getEpochSecond());

        // Quand on vérifie la signature
        var event = stripe.verifyWebhook(payload, header);

        // Alors l'événement est décodé
        assertThat(event.path("type").asText()).isEqualTo("checkout.session.completed");
    }

    @Test
    void refuseUnWebhookAuContenuModifie() throws Exception {
        // Étant donné une signature calculée sur un autre contenu
        String header = sign("{\"type\":\"a\"}", Instant.now().getEpochSecond());

        // Quand on vérifie un contenu différent
        // Alors la vérification échoue
        assertThatThrownBy(() -> stripe.verifyWebhook("{\"type\":\"b\"}", header)).isInstanceOf(ApiException.class);
    }

    @Test
    void refuseUnWebhookTropAncien() throws Exception {
        // Étant donné un événement signé il y a une heure
        String payload = "{}";
        String header = sign(payload, Instant.now().getEpochSecond() - 3600);

        // Quand on vérifie la signature
        // Alors elle est rejetée comme expirée
        assertThatThrownBy(() -> stripe.verifyWebhook(payload, header)).isInstanceOf(ApiException.class);
    }
}
