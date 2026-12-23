package tn.tunisieholidays.web;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.dto.BookingDtos.BookingRequest;
import tn.tunisieholidays.dto.BookingDtos.BookingView;
import tn.tunisieholidays.dto.BookingDtos.QuoteView;
import tn.tunisieholidays.dto.BookingDtos.Stay;
import tn.tunisieholidays.service.booking.BookingService;
import tn.tunisieholidays.service.booking.StripeService;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Parcours de réservation public : devis, création, suivi et annulation par le client, webhook de paiement.
 */
@RestController
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final StripeService stripeService;
    private final tn.tunisieholidays.service.billing.SubscriptionService subscriptionService;

    @GetMapping("/api/bookings/quote")
    public QuoteView quote(@RequestParam OfferType type, @RequestParam Long offerId,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
                           @RequestParam(required = false) Integer guests,
                           @RequestParam(required = false) Integer rooms,
                           @RequestParam(required = false) String pickupCode,
                           @RequestParam(required = false) String returnCode,
                           @RequestParam(defaultValue = "false") boolean track,
                           HttpServletRequest request) {
        return bookingService.quote(type, offerId,
                new Stay(startDate, endDate, startTime, endTime, guests, rooms, pickupCode, returnCode), track, request);
    }

    @PostMapping("/api/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingView create(@Valid @RequestBody BookingRequest request) {
        return bookingService.create(request);
    }

    @GetMapping("/api/bookings/{reference}")
    public BookingView view(@PathVariable String reference, @RequestParam String token) {
        return bookingService.view(reference, token);
    }

    @PostMapping("/api/bookings/{reference}/payment")
    public BookingView retryPayment(@PathVariable String reference, @RequestParam String token) {
        return bookingService.retryPayment(reference, token);
    }

    @PostMapping("/api/bookings/{reference}/cancel")
    public BookingView cancel(@PathVariable String reference, @RequestParam String token) {
        return bookingService.cancelByCustomer(reference, token);
    }

    @PostMapping("/api/payments/stripe/webhook")
    public ResponseEntity<Void> stripeWebhook(@RequestBody String payload,
                                              @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        JsonNode event = stripeService.verifyWebhook(payload, signature);
        String type = event.path("type").asText();
        JsonNode session = event.path("data").path("object");
        boolean paid = (type.equals("checkout.session.completed") || type.equals("checkout.session.async_payment_succeeded"))
                && "paid".equals(session.path("payment_status").asText());
        if (!paid || !subscriptionService.handlePaidSession(session)) {
            bookingService.handleStripeEvent(event);
        }
        return ResponseEntity.ok().build();
    }
}
