package tn.tunisieholidays.service.booking;

import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.Booking;
import tn.tunisieholidays.domain.BookingStatus;
import tn.tunisieholidays.domain.PaymentMethod;
import tn.tunisieholidays.domain.PaymentStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Envoie les e-mails transactionnels des réservations au client, au partenaire et à l'équipe Tunisie-Holidays.
 * Les envois sont asynchrones et n'interrompent jamais le parcours de réservation en cas d'échec SMTP.
 */
@Slf4j
@Service
public class BookingMailer {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH'h'mm");

    private final ObjectProvider<JavaMailSender> mailSender;
    private final AppProperties properties;

    public BookingMailer(ObjectProvider<JavaMailSender> mailSender, AppProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    /**
     * Instantané des informations d'une réservation, détaché de la session JPA pour l'envoi asynchrone.
     */
    public record Snapshot(String reference, String token, BookingStatus status, PaymentMethod paymentMethod,
                           PaymentStatus paymentStatus, String partnerName, String partnerEmail, String offerLabel,
                           String locationLabel, String returnLabel, LocalDate startDate, LocalDate endDate, LocalTime startTime,
                           LocalTime endTime, int units, int guests, String customerName, String customerEmail,
                           String customerPhone, String customerMessage, BigDecimal totalAmount, String currency,
                           BigDecimal commissionAmount, String partnerNote) {

        public static Snapshot of(Booking b) {
            return new Snapshot(b.getReference(), b.getAccessToken(), b.getStatus(), b.getPaymentMethod(),
                    b.getPaymentStatus(), b.getPartner().getName(), b.getPartner().getEmail(), b.getOfferLabel(),
                    b.getLocationLabel(), b.getReturnLabel(), b.getStartDate(), b.getEndDate(), b.getStartTime(), b.getEndTime(),
                    b.getUnits(), b.getGuests(), b.getCustomerName(), b.getCustomerEmail(), b.getCustomerPhone(),
                    b.getCustomerMessage(), b.getTotalAmount(), b.getCurrency(), b.getCommissionAmount(),
                    b.getPartnerNote());
        }
    }

    /**
     * Nouvelle demande à traiter : prévient le partenaire, accuse réception au client et informe l'équipe.
     */
    @Async
    public void newBooking(Snapshot b) {
        String paid = b.paymentMethod() == PaymentMethod.ONLINE
                ? "Le client a payé en ligne : " + money(b.totalAmount(), b.currency()) + "."
                : "Paiement sur place à la remise : " + money(b.totalAmount(), b.currency()) + ".";
        send(b.partnerEmail(), "Nouvelle réservation " + b.reference() + " — " + b.offerLabel(),
                page("Nouvelle réservation à confirmer",
                        "<p>Bonjour " + esc(b.partnerName()) + ",</p>"
                                + "<p>Vous avez reçu une nouvelle réservation sur Tunisie-Holidays.com. "
                                + "Merci de l'accepter ou de la refuser rapidement depuis votre espace partenaire.</p>"
                                + summary(b, false)
                                + "<p>" + esc(paid) + " Commission Tunisie-Holidays : "
                                + money(b.commissionAmount(), b.currency()) + ".</p>"
                                + button(url("/partenaire/reservations"), "Gérer la réservation")));
        String intro = b.paymentMethod() == PaymentMethod.ONLINE
                ? "Votre paiement a bien été reçu. Votre réservation est transmise à " + esc(b.partnerName())
                + " qui va la confirmer très rapidement."
                : "Votre demande de réservation est transmise à " + esc(b.partnerName())
                + " qui va la confirmer très rapidement. Vous réglerez sur place.";
        send(b.customerEmail(), "Réservation " + b.reference() + " reçue — " + b.offerLabel(),
                page("Merci pour votre réservation",
                        "<p>Bonjour " + esc(b.customerName()) + ",</p><p>" + intro + "</p>"
                                + summary(b, false)
                                + button(customerLink(b), "Suivre ma réservation")));
        String notify = properties.mail() == null ? null : properties.mail().notifyEmail();
        if (notify != null && !notify.isBlank()) {
            send(notify, "[Tunisie-Holidays] Réservation " + b.reference() + " — " + b.partnerName(),
                    page("Nouvelle réservation", summary(b, true)
                            + "<p>Commission : " + money(b.commissionAmount(), b.currency()) + "</p>"));
        }
    }

    /**
     * Informe le client d'une décision du partenaire ou d'une annulation.
     */
    @Async
    public void statusChanged(Snapshot b) {
        String title;
        String body;
        switch (b.status()) {
            case CONFIRMED -> {
                title = "Réservation confirmée";
                body = "Bonne nouvelle : " + esc(b.partnerName()) + " a confirmé votre réservation.";
            }
            case REJECTED -> {
                title = "Réservation non disponible";
                body = esc(b.partnerName()) + " n'a malheureusement pas pu accepter votre réservation."
                        + (b.paymentStatus() == PaymentStatus.REFUNDED
                        ? " Votre paiement est intégralement remboursé sur votre carte (sous 5 à 10 jours)." : "");
            }
            case CANCELLED -> {
                title = "Réservation annulée";
                body = "Votre réservation a été annulée."
                        + (b.paymentStatus() == PaymentStatus.REFUNDED
                        ? " Votre paiement est intégralement remboursé sur votre carte (sous 5 à 10 jours)." : "");
            }
            default -> {
                return;
            }
        }
        String note = b.partnerNote() == null || b.partnerNote().isBlank() ? ""
                : "<p><strong>Message de " + esc(b.partnerName()) + " :</strong><br>" + esc(b.partnerNote()) + "</p>";
        send(b.customerEmail(), title + " — " + b.reference(),
                page(title, "<p>Bonjour " + esc(b.customerName()) + ",</p><p>" + body + "</p>" + note
                        + summary(b, false) + button(customerLink(b), "Voir ma réservation")));
    }

    /**
     * Prévient le partenaire que le client a annulé sa demande.
     */
    @Async
    public void cancelledByCustomer(Snapshot b) {
        send(b.partnerEmail(), "Réservation " + b.reference() + " annulée par le client",
                page("Réservation annulée", "<p>Bonjour " + esc(b.partnerName()) + ",</p>"
                        + "<p>Le client a annulé la réservation suivante. Aucune action n'est nécessaire.</p>"
                        + summary(b, false)));
    }

    private String summary(Snapshot b, boolean withCustomer) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Référence", b.reference()});
        rows.add(new String[]{"Offre", b.offerLabel()});
        if (b.locationLabel() != null) {
            rows.add(new String[]{"Lieu", b.locationLabel()});
        }
        if (b.returnLabel() != null) {
            rows.add(new String[]{"Retour", b.returnLabel()});
        }
        rows.add(new String[]{b.endDate() == null ? "Date" : "Du", dateTime(b.startDate(), b.startTime())});
        if (b.endDate() != null) {
            rows.add(new String[]{"Au", dateTime(b.endDate(), b.endTime())});
        }
        rows.add(new String[]{"Personnes", String.valueOf(b.guests())});
        rows.add(new String[]{"Montant", money(b.totalAmount(), b.currency())});
        rows.add(new String[]{"Paiement", b.paymentMethod() == PaymentMethod.ONLINE ? "En ligne par carte" : "Sur place"});
        if (withCustomer) {
            rows.add(new String[]{"Client", b.customerName() + " — " + b.customerEmail() + " — " + b.customerPhone()});
        }
        StringBuilder html = new StringBuilder("<table style=\"border-collapse:collapse;width:100%;margin:16px 0\">");
        for (String[] r : rows) {
            html.append("<tr><td style=\"padding:6px 12px 6px 0;color:#5b6b82;white-space:nowrap\">")
                    .append(esc(r[0])).append("</td><td style=\"padding:6px 0;font-weight:600\">")
                    .append(esc(r[1])).append("</td></tr>");
        }
        return html.append("</table>").toString();
    }

    private String page(String title, String content) {
        return "<div style=\"font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#13233f\">"
                + "<div style=\"background:#0b3a82;color:#fff;padding:18px 24px;border-radius:12px 12px 0 0\">"
                + "<strong style=\"font-size:18px\">Tunisie-Holidays.com</strong></div>"
                + "<div style=\"border:1px solid #e3e8f0;border-top:0;padding:24px;border-radius:0 0 12px 12px\">"
                + "<h2 style=\"margin-top:0\">" + esc(title) + "</h2>" + content
                + "<p style=\"color:#5b6b82;font-size:12px;margin-top:24px\">Tunisie-Holidays.com — "
                + "le moteur de recherche du voyage en Tunisie.</p></div></div>";
    }

    private String button(String href, String label) {
        return "<p style=\"margin:24px 0\"><a href=\"" + esc(href) + "\" style=\"background:#f28c1c;color:#fff;"
                + "padding:12px 20px;border-radius:8px;text-decoration:none;font-weight:700\">" + esc(label) + "</a></p>";
    }

    private String customerLink(Snapshot b) {
        return url("/reservation/" + b.reference() + "?token=" + b.token());
    }

    private String url(String path) {
        String base = properties.booking() == null || properties.booking().publicUrl() == null
                ? "" : properties.booking().publicUrl().replaceAll("/+$", "");
        return base + path;
    }

    private void send(String to, String subject, String html) {
        JavaMailSender sender = mailSender.getIfAvailable();
        boolean noHost = sender instanceof JavaMailSenderImpl impl && (impl.getHost() == null || impl.getHost().isBlank());
        if (sender == null || noHost || to == null || to.isBlank()) {
            log.info("E-mail non envoyé (SMTP non configuré) : {} → {}", subject, to);
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            String from = properties.mail() == null ? null : properties.mail().from();
            if (from != null && !from.isBlank()) {
                helper.setFrom(from);
            }
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
        } catch (Exception ex) {
            log.error("Envoi de l'e-mail « {} » à {} impossible : {}", subject, to, ex.getMessage());
        }
    }

    private static String dateTime(LocalDate date, LocalTime time) {
        String d = DATE.format(date);
        return time == null ? d : d + " à " + TIME.format(time);
    }

    private static String money(BigDecimal amount, String currency) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " " + currency;
    }

    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}
