package tn.tunisieholidays.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Bootstrap bootstrap, Amadeus amadeus, Booking booking, Stripe stripe,
                            Mail mail, Media media) {

    public record Jwt(String secret, long expirationMinutes) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Bootstrap(String adminEmail, String adminPassword, String demoPartnerPassword) {
    }

    public record Amadeus(boolean enabled, String baseUrl, String clientId, String clientSecret,
                          int maxResults, String bookingUrlTemplate) {
    }

    public record Booking(java.math.BigDecimal commissionRate, String publicUrl) {
    }

    public record Media(String dir, long maxBytes) {
    }

    public record Stripe(String secretKey, String webhookSecret, String currency) {

        public boolean enabled() {
            return secretKey != null && !secretKey.isBlank();
        }
    }

    public record Mail(String from, String notifyEmail) {
    }
}
