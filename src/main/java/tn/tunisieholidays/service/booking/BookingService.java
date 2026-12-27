package tn.tunisieholidays.service.booking;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.config.AppProperties;
import tn.tunisieholidays.domain.ActivityOffer;
import tn.tunisieholidays.domain.Booking;
import tn.tunisieholidays.domain.BookingStatus;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.DeliveryZone;
import tn.tunisieholidays.domain.Hotel;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.domain.Partner;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.PaymentMethod;
import tn.tunisieholidays.domain.PaymentStatus;
import tn.tunisieholidays.domain.RentalOffer;
import tn.tunisieholidays.domain.RoomType;
import tn.tunisieholidays.dto.BookingDtos.AdminBookingView;
import tn.tunisieholidays.dto.BookingDtos.AdminBookings;
import tn.tunisieholidays.dto.BookingDtos.BookingRequest;
import tn.tunisieholidays.dto.BookingDtos.BookingView;
import tn.tunisieholidays.dto.BookingDtos.FinanceLine;
import tn.tunisieholidays.dto.BookingDtos.PartnerBookingView;
import tn.tunisieholidays.dto.BookingDtos.PickupChoice;
import tn.tunisieholidays.dto.BookingDtos.QuoteView;
import tn.tunisieholidays.dto.BookingDtos.Stay;
import tn.tunisieholidays.repository.ActivityOfferRepository;
import tn.tunisieholidays.repository.BookingRepository;
import tn.tunisieholidays.repository.CarOfferRepository;
import tn.tunisieholidays.repository.RentalOfferRepository;
import tn.tunisieholidays.repository.RoomTypeRepository;
import tn.tunisieholidays.security.AuthPrincipal;
import tn.tunisieholidays.service.ClickService;
import tn.tunisieholidays.service.CurrencyService;
import tn.tunisieholidays.service.hotel.Inventory;
import tn.tunisieholidays.service.search.RatePricing;
import tn.tunisieholidays.service.search.Stays;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Réservation en ligne des offres partenaires : devis, création avec paiement sur place ou par carte,
 * suivi par le client, traitement par le partenaire et suivi des commissions par l'administration.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final LocalTime DEFAULT_CAR_TIME = LocalTime.of(10, 0);
    private static final Set<BookingStatus> CONTACT_VISIBLE = EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED);
    private static final Set<BookingStatus> EARNING = EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED);

    private final SecureRandom random = new SecureRandom();

    private final BookingRepository bookingRepository;
    private final CarOfferRepository carRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final RentalOfferRepository rentalRepository;
    private final ActivityOfferRepository activityRepository;
    private final Inventory inventory;
    private final CurrencyService currencyService;
    private final tn.tunisieholidays.service.billing.CommissionService commissionService;
    private final StripeService stripe;
    private final BookingMailer mailer;
    private final ClickService clickService;
    private final AppProperties properties;

    /**
     * Prix détaillé d'une offre pour un séjour donné, dans la devise de l'offre.
     */
    private record Priced(boolean active, Partner partner, String label, String locationLabel, String returnLabel,
                          List<String> details, String imageUrl, List<PickupChoice> pickupChoices, String pickupCode,
                          String returnCode, String conditions,
                          LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime, int units,
                          String unitLabel, int guests, Integer rooms, BigDecimal total, String currency) {

        BigDecimal unitPrice() {
            return total.divide(BigDecimal.valueOf(Math.max(1, units)), 2, RoundingMode.HALF_UP);
        }
    }

    @Transactional
    public QuoteView quote(OfferType type, Long offerId, Stay stay, boolean track, HttpServletRequest request) {
        Priced p = price(type, offerId, stay, false);
        if (track) {
            clickService.recordBookingView(type, offerId, p.partner().getId(), request);
        }
        BigDecimal online = onlineAmount(p.total(), p.currency());
        return new QuoteView(type, offerId, p.partner().getName(), p.label(), p.locationLabel(), p.details(),
                p.imageUrl(), p.pickupChoices(), p.pickupCode(), p.returnCode(), p.conditions(), p.startDate(), p.endDate(),
                p.startTime(), p.endTime(), p.units(), p.unitLabel(), p.guests(), p.rooms(), p.unitPrice(),
                p.total(), p.currency(), stripe.enabled(), online, online == null ? null : stripe.currency());
    }

    @Transactional
    public BookingView create(BookingRequest r) {
        if (r.paymentMethod() == PaymentMethod.ONLINE && !stripe.enabled()) {
            throw ApiException.badRequest("Le paiement en ligne n'est pas encore disponible, choisissez le paiement sur place");
        }
        Priced p = price(r.offerType(), r.offerId(), r.stay(), true);
        Booking b = new Booking();
        b.setReference(newReference());
        b.setAccessToken(HexFormat.of().formatHex(randomBytes(24)));
        b.setOfferType(r.offerType());
        b.setOfferId(r.offerId());
        b.setPartner(p.partner());
        b.setOfferLabel(truncate(p.label(), 250));
        b.setLocationLabel(p.locationLabel() == null ? null : truncate(p.locationLabel(), 250));
        b.setReturnLabel(p.returnLabel() == null ? null : truncate(p.returnLabel(), 250));
        b.setStartDate(p.startDate());
        b.setEndDate(p.endDate());
        b.setStartTime(p.startTime());
        b.setEndTime(p.endTime());
        b.setUnits(p.units());
        b.setGuests(p.guests());
        b.setRooms(p.rooms());
        b.setCustomerName(r.customerName().trim());
        b.setCustomerEmail(r.customerEmail().trim().toLowerCase(Locale.ROOT));
        b.setCustomerPhone(r.customerPhone().trim());
        b.setCustomerMessage(r.customerMessage() == null || r.customerMessage().isBlank() ? null : r.customerMessage().trim());
        b.setUnitPrice(p.unitPrice());
        b.setTotalAmount(p.total());
        b.setCurrency(p.currency());
        BigDecimal rate = p.partner().getCommissionRate() != null ? p.partner().getCommissionRate()
                : commissionService.rateFor(tn.tunisieholidays.domain.CommissionCategory.of(r.offerType(),
                r.offerType() == OfferType.HOTEL
                        ? roomTypeRepository.findById(r.offerId()).map(rt -> rt.getHotel().getType()).orElse(null)
                        : null));
        b.setCommissionRate(rate);
        b.setCommissionAmount(p.total().multiply(rate).setScale(2, RoundingMode.HALF_UP));
        b.setPaymentMethod(r.paymentMethod());
        b.setPaymentStatus(PaymentStatus.UNPAID);
        String checkoutUrl = null;
        if (r.paymentMethod() == PaymentMethod.ONLINE) {
            b.setStatus(BookingStatus.AWAITING_PAYMENT);
            b.setOnlineAmount(onlineAmount(p.total(), p.currency()));
            b.setOnlineCurrency(stripe.currency());
            bookingRepository.save(b);
            checkoutUrl = startCheckout(b);
        } else {
            b.setStatus(BookingStatus.PENDING);
            bookingRepository.save(b);
            mailer.newBooking(BookingMailer.Snapshot.of(b));
        }
        return toView(b, checkoutUrl);
    }

    @Transactional
    public BookingView view(String reference, String token) {
        Booking b = requireCustomer(reference, token);
        syncPayment(b);
        return toView(b, null);
    }

    /**
     * Relance le paiement par carte d'une réservation restée en attente de paiement.
     */
    @Transactional
    public BookingView retryPayment(String reference, String token) {
        Booking b = requireCustomer(reference, token);
        syncPayment(b);
        if (b.getStatus() != BookingStatus.AWAITING_PAYMENT) {
            return toView(b, null);
        }
        return toView(b, startCheckout(b));
    }

    @Transactional
    public BookingView cancelByCustomer(String reference, String token) {
        Booking b = requireCustomer(reference, token);
        syncPayment(b);
        if (b.getStatus() != BookingStatus.PENDING && b.getStatus() != BookingStatus.AWAITING_PAYMENT) {
            throw ApiException.badRequest("Cette réservation ne peut plus être annulée en ligne, contactez Tunisie-Holidays");
        }
        boolean notifyPartner = b.getStatus() == BookingStatus.PENDING;
        refundIfPaid(b);
        b.setStatus(BookingStatus.CANCELLED);
        b.setDecidedAt(Instant.now());
        if (notifyPartner) {
            mailer.cancelledByCustomer(BookingMailer.Snapshot.of(b));
        }
        mailer.statusChanged(BookingMailer.Snapshot.of(b));
        return toView(b, null);
    }

    /**
     * Traite un événement Stripe vérifié : confirme le paiement des sessions Checkout réglées.
     */
    @Transactional
    public void handleStripeEvent(JsonNode event) {
        String type = event.path("type").asText();
        if (!type.equals("checkout.session.completed") && !type.equals("checkout.session.async_payment_succeeded")) {
            return;
        }
        JsonNode session = event.path("data").path("object");
        if (!"paid".equals(session.path("payment_status").asText())) {
            return;
        }
        bookingRepository.findByStripeSessionId(session.path("id").asText())
                .ifPresentOrElse(b -> markPaid(b, session.path("payment_intent").asText(null)),
                        () -> log.warn("Session Stripe {} sans réservation", session.path("id").asText()));
    }

    @Transactional(readOnly = true)
    public List<PartnerBookingView> partnerBookings(AuthPrincipal principal) {
        Long partnerId = requirePartner(principal);
        return bookingRepository.findForPartner(partnerId, BookingStatus.AWAITING_PAYMENT).stream()
                .map(this::toPartnerView)
                .toList();
    }

    @Transactional
    public PartnerBookingView confirm(AuthPrincipal principal, Long id, String note) {
        Booking b = requireOwned(principal, id);
        requireStatus(b, BookingStatus.PENDING);
        b.setStatus(BookingStatus.CONFIRMED);
        b.setPartnerNote(clean(note));
        b.setDecidedAt(Instant.now());
        mailer.statusChanged(BookingMailer.Snapshot.of(b));
        return toPartnerView(b);
    }

    @Transactional
    public PartnerBookingView reject(AuthPrincipal principal, Long id, String note) {
        Booking b = requireOwned(principal, id);
        requireStatus(b, BookingStatus.PENDING);
        refundIfPaid(b);
        b.setStatus(BookingStatus.REJECTED);
        b.setPartnerNote(clean(note));
        b.setDecidedAt(Instant.now());
        mailer.statusChanged(BookingMailer.Snapshot.of(b));
        return toPartnerView(b);
    }

    @Transactional
    public PartnerBookingView complete(AuthPrincipal principal, Long id) {
        Booking b = requireOwned(principal, id);
        requireStatus(b, BookingStatus.CONFIRMED);
        b.setStatus(BookingStatus.COMPLETED);
        if (b.getPaymentMethod() == PaymentMethod.ONSITE && b.getPaymentStatus() == PaymentStatus.UNPAID) {
            b.setPaymentStatus(PaymentStatus.PAID);
            b.setPaidAt(Instant.now());
        }
        return toPartnerView(b);
    }

    @Transactional
    public PartnerBookingView cancelByPartner(AuthPrincipal principal, Long id, String note) {
        Booking b = requireOwned(principal, id);
        requireStatus(b, BookingStatus.CONFIRMED);
        refundIfPaid(b);
        b.setStatus(BookingStatus.CANCELLED);
        b.setPartnerNote(clean(note));
        b.setDecidedAt(Instant.now());
        mailer.statusChanged(BookingMailer.Snapshot.of(b));
        return toPartnerView(b);
    }

    @Transactional(readOnly = true)
    public AdminBookings adminBookings() {
        List<Booking> all = bookingRepository.findAllWithPartner();
        Map<String, BigDecimal[]> sums = new TreeMap<>();
        Map<String, Long> counts = new TreeMap<>();
        for (Booking b : all) {
            if (!EARNING.contains(b.getStatus())) {
                continue;
            }
            BigDecimal[] s = sums.computeIfAbsent(b.getCurrency(),
                    c -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            counts.merge(b.getCurrency(), 1L, Long::sum);
            s[0] = s[0].add(b.getCommissionAmount());
            if (b.getSettledAt() == null) {
                if (b.getPaymentMethod() == PaymentMethod.ONSITE && b.getStatus() == BookingStatus.COMPLETED) {
                    s[1] = s[1].add(b.getCommissionAmount());
                } else if (b.getPaymentMethod() == PaymentMethod.ONLINE && b.getPaymentStatus() == PaymentStatus.PAID) {
                    s[2] = s[2].add(partnerAmount(b));
                }
            }
        }
        List<FinanceLine> finance = sums.entrySet().stream()
                .map(e -> new FinanceLine(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2],
                        counts.getOrDefault(e.getKey(), 0L)))
                .toList();
        List<AdminBookingView> views = all.stream()
                .filter(b -> b.getStatus() != BookingStatus.AWAITING_PAYMENT)
                .map(b -> new AdminBookingView(b.getId(), b.getReference(), b.getStatus(), b.getPaymentMethod(),
                        b.getPaymentStatus(), b.getPartner().getName(), b.getOfferType(), b.getOfferLabel(),
                        b.getStartDate(), b.getCustomerName(), b.getTotalAmount(), b.getCurrency(),
                        b.getCommissionRate(), b.getCommissionAmount(), partnerAmount(b), b.getOnlineAmount(), b.getOnlineCurrency(),
                        b.getCreatedAt(), b.getSettledAt()))
                .toList();
        return new AdminBookings(views, finance);
    }

    /**
     * Marque comme réglé le solde d'une réservation : commission encaissée auprès du partenaire (paiement sur place)
     * ou montant reversé au partenaire (paiement en ligne).
     */
    @Transactional
    public void settle(Long id) {
        Booking b = bookingRepository.findById(id).orElseThrow(() -> ApiException.notFound("Réservation introuvable"));
        if (!EARNING.contains(b.getStatus())) {
            throw ApiException.badRequest("Seules les réservations confirmées ou terminées peuvent être soldées");
        }
        b.setSettledAt(b.getSettledAt() == null ? Instant.now() : null);
    }

    private Priced price(OfferType type, Long offerId, Stay stay, boolean lock) {
        if (stay == null || stay.startDate() == null) {
            throw ApiException.badRequest("La date est obligatoire");
        }
        if (stay.startDate().isBefore(LocalDate.now())) {
            throw ApiException.badRequest("La date est passée");
        }
        Priced p = switch (type) {
            case CAR -> priceCar((lock ? carRepository.lockById(offerId) : carRepository.findById(offerId))
                    .orElseThrow(this::offerNotFound), stay);
            case HOTEL -> priceHotel((lock ? roomTypeRepository.lockById(offerId) : roomTypeRepository.findById(offerId))
                    .orElseThrow(this::offerNotFound), stay);
            case RENTAL -> priceRental((lock ? rentalRepository.lockById(offerId) : rentalRepository.findById(offerId))
                    .orElseThrow(this::offerNotFound), stay);
            case ACTIVITY -> priceActivity(activityRepository.findById(offerId).orElseThrow(this::offerNotFound), stay);
            default -> throw ApiException.badRequest("Ce type d'offre ne se réserve pas sur le site");
        };
        if (!p.active() || p.partner() == null || p.partner().getStatus() != PartnerStatus.ACTIVE) {
            throw ApiException.badRequest("Cette offre n'est plus disponible");
        }
        return p;
    }

    private Priced priceCar(CarOffer o, Stay s) {
        if (s.endDate() == null) {
            throw ApiException.badRequest("La date de restitution est obligatoire");
        }
        LocalTime startTime = s.startTime() == null ? DEFAULT_CAR_TIME : s.startTime();
        LocalTime endTime = s.endTime() == null ? startTime : s.endTime();
        int days = Stays.rentalDays(LocalDateTime.of(s.startDate(), startTime), LocalDateTime.of(s.endDate(), endTime));
        if (days < o.getMinRentalDays()) {
            throw ApiException.badRequest("Ce véhicule se loue au minimum " + o.getMinRentalDays() + " jours");
        }
        List<PickupChoice> choices = new ArrayList<>();
        String agencyLabel = o.getAgency() == null ? o.getPickupLabel()
                : o.getAgency().getName() + " (" + o.getPickupLabel() + ")";
        choices.add(new PickupChoice(o.getPickupCode().toUpperCase(Locale.ROOT), agencyLabel, false));
        for (DeliveryZone z : o.getDeliveryZones()) {
            choices.add(new PickupChoice(z.getCode().toUpperCase(Locale.ROOT), z.getLabel(), true));
        }
        PickupChoice pickup = choose(choices, s.pickupCode(), "Ce lieu de prise en charge n'est pas proposé pour ce véhicule");
        PickupChoice drop = s.returnCode() == null || s.returnCode().isBlank() ? pickup
                : choose(choices, s.returnCode(), "Ce lieu de restitution n'est pas proposé pour ce véhicule");
        int free = inventory.freeCars(List.of(o), s.startDate(), s.endDate()).getOrDefault(o.getId(), 0);
        if (free < 1) {
            throw ApiException.badRequest("Ce véhicule n'est plus disponible pour ces dates");
        }
        String location = (pickup.delivery() ? "Livraison : " : "Retrait en agence : ") + pickup.label();
        String returnLabel = (drop.delivery() ? "Reprise : " : "Retour en agence : ") + drop.label();
        List<String> details = new ArrayList<>();
        details.add(o.getCategory().name().charAt(0) + o.getCategory().name().substring(1).toLowerCase(Locale.ROOT)
                + " · " + (o.getTransmission().name().equals("AUTOMATIC") ? "Automatique" : "Manuelle")
                + " · " + o.getSeats() + " places");
        details.add("Conducteur : " + o.getMinDriverAge() + " ans minimum, permis depuis "
                + o.getMinLicenseYears() + " an" + (o.getMinLicenseYears() > 1 ? "s" : "") + " minimum");
        if (o.getMinRentalDays() > 1) {
            details.add("Location de " + o.getMinRentalDays() + " jours minimum");
        }
        if (o.getDepositAmount() != null && o.getDepositAmount().signum() > 0) {
            details.add("Caution : " + o.getDepositAmount().setScale(0, RoundingMode.HALF_UP) + " " + o.getCurrency());
        }
        details.add(o.isUnlimitedMileage() ? "Kilométrage illimité" : "Kilométrage limité");
        if (!o.getRatePeriods().isEmpty()) {
            details.add("Tarif saisonnier appliqué jour par jour");
        }
        BigDecimal total = RatePricing.total(o.getPrice(), o.getRatePeriods(), s.startDate(), days);
        return new Priced(o.isActive(), o.getPartner(), o.getModel() + " ou similaire", location, returnLabel, details,
                o.getImageUrl(), choices, pickup.code(), drop.code(), o.getRentalConditions(), s.startDate(),
                s.endDate(), startTime, endTime, days, "jour", 1, null, total, o.getCurrency());
    }

    private PickupChoice choose(List<PickupChoice> choices, String code, String error) {
        if (code == null || code.isBlank()) {
            return choices.get(0);
        }
        return choices.stream().filter(c -> c.code().equalsIgnoreCase(code.trim())).findFirst()
                .orElseThrow(() -> ApiException.badRequest(error));
    }

    private Priced priceHotel(RoomType room, Stay s) {
        Hotel h = room.getHotel();
        int nights = Stays.nights(s.startDate(), s.endDate());
        int rooms = s.rooms() == null ? 1 : s.rooms();
        int guests = s.guests() == null ? 2 : s.guests();
        if (guests > room.getCapacity() * rooms) {
            throw ApiException.badRequest("Trop de voyageurs : " + room.getName() + " accueille " + room.getCapacity()
                    + " personne(s) par chambre");
        }
        int free = inventory.freeRooms(List.of(room), s.startDate(), s.endDate()).getOrDefault(room.getId(), 0);
        if (free < rooms) {
            throw ApiException.badRequest(free == 0 ? "Plus de chambre de ce type disponible pour ces dates"
                    : "Seulement " + free + " chambre(s) de ce type disponible(s) pour ces dates");
        }
        BigDecimal perRoom = RatePricing.total(room.getPrice(), room.getRatePeriods(), s.startDate(), nights);
        BigDecimal total = perRoom.multiply(BigDecimal.valueOf(rooms)).setScale(2, RoundingMode.HALF_UP);
        List<String> details = new ArrayList<>();
        details.add(room.getName() + " · " + board(room.getBoard().name()));
        details.add(rooms + " chambre" + (rooms > 1 ? "s" : "") + " · " + guests + " voyageur" + (guests > 1 ? "s" : ""));
        details.add(room.isFreeCancellation() ? "Annulation gratuite" : "Non remboursable");
        if (h.getCheckInTime() != null || h.getCheckOutTime() != null) {
            details.add("Arrivée " + (h.getCheckInTime() == null ? "—" : "dès " + h.getCheckInTime())
                    + " · départ " + (h.getCheckOutTime() == null ? "—" : "avant " + h.getCheckOutTime()));
        }
        boolean active = room.isActive() && h.getStatus() == HotelStatus.PUBLISHED;
        return new Priced(active, h.getOwner(), h.getName() + " — " + room.getName(), h.getDestination().getName(),
                null, details, h.getImageUrl(), List.of(), null, null, h.getPracticalInfo(), s.startDate(),
                s.endDate(), null, null, nights * rooms, "nuit", guests, rooms, total, room.getCurrency());
    }

    private Priced priceRental(RentalOffer o, Stay s) {
        int nights = Stays.nights(s.startDate(), s.endDate());
        if (nights < o.getMinNights()) {
            throw ApiException.badRequest("Ce logement se loue au minimum " + o.getMinNights() + " nuits");
        }
        int guests = s.guests() == null ? 2 : s.guests();
        if (guests > o.getCapacity()) {
            throw ApiException.badRequest("Ce logement accueille au maximum " + o.getCapacity() + " personnes");
        }
        if (inventory.freeUnits(OfferType.RENTAL, Map.of(o.getId(), 1), s.startDate(), s.endDate())
                .getOrDefault(o.getId(), 0) < 1) {
            throw ApiException.badRequest("Ce logement est déjà réservé sur ces dates");
        }
        BigDecimal total = o.getPrice().multiply(BigDecimal.valueOf(nights)).setScale(2, RoundingMode.HALF_UP);
        List<String> details = List.of(o.getBedrooms() + " chambre(s) · " + o.getBathrooms() + " salle(s) de bain",
                "Jusqu'à " + o.getCapacity() + " personnes");
        return new Priced(o.isActive(), o.getPartner(), o.getTitle(), o.getDestination().getName(), null, details,
                o.getImageUrl(), List.of(), null, null, null, s.startDate(), s.endDate(), null, null, nights, "nuit",
                guests, null, total, o.getCurrency());
    }

    private Priced priceActivity(ActivityOffer o, Stay s) {
        int participants = s.guests() == null ? 1 : s.guests();
        BigDecimal total = o.getPrice().multiply(BigDecimal.valueOf(participants)).setScale(2, RoundingMode.HALF_UP);
        List<String> details = new ArrayList<>();
        if (o.getDurationHours() != null) {
            details.add("Durée : " + o.getDurationHours().stripTrailingZeros().toPlainString() + " h");
        }
        if (o.getMeetingPoint() != null) {
            details.add("Rendez-vous : " + o.getMeetingPoint());
        }
        return new Priced(o.isActive(), o.getPartner(), o.getTitle(), o.getDestination().getName(), null, details,
                o.getImageUrl(), List.of(), null, null, null, s.startDate(), null, s.startTime(), null, participants,
                "personne", participants, null, total, o.getCurrency());
    }

    private String startCheckout(Booking b) {
        String base = publicUrl() + "/reservation/" + b.getReference() + "?token=" + b.getAccessToken();
        StripeService.CheckoutSession session = stripe.createCheckout(b.getReference(), b.getOfferLabel(),
                b.getOnlineAmount(), b.getCustomerEmail(), base + "&paiement=ok", base + "&paiement=annule");
        b.setStripeSessionId(session.id());
        return session.url();
    }

    private void syncPayment(Booking b) {
        if (b.getStatus() != BookingStatus.AWAITING_PAYMENT || b.getStripeSessionId() == null || !stripe.enabled()) {
            return;
        }
        JsonNode session = stripe.retrieveSession(b.getStripeSessionId());
        if (session != null && "paid".equals(session.path("payment_status").asText())) {
            markPaid(b, session.path("payment_intent").asText(null));
        }
    }

    private void markPaid(Booking b, String paymentIntent) {
        if (b.getStatus() != BookingStatus.AWAITING_PAYMENT) {
            return;
        }
        b.setStatus(BookingStatus.PENDING);
        b.setPaymentStatus(PaymentStatus.PAID);
        b.setPaidAt(Instant.now());
        b.setStripePaymentIntent(paymentIntent);
        mailer.newBooking(BookingMailer.Snapshot.of(b));
    }

    private void refundIfPaid(Booking b) {
        if (b.getPaymentMethod() == PaymentMethod.ONLINE && b.getPaymentStatus() == PaymentStatus.PAID
                && b.getStripePaymentIntent() != null) {
            stripe.refund(b.getStripePaymentIntent());
            b.setPaymentStatus(PaymentStatus.REFUNDED);
        }
    }

    private BigDecimal onlineAmount(BigDecimal total, String currency) {
        if (!stripe.enabled()) {
            return null;
        }
        return currencyService.converter(stripe.currency()).convert(total, currency);
    }

    private BookingView toView(Booking b, String checkoutUrl) {
        return new BookingView(b.getReference(), b.getAccessToken(), b.getStatus(), b.getPaymentMethod(),
                b.getPaymentStatus(), b.getOfferType(), b.getOfferId(), b.getPartner().getName(), b.getOfferLabel(),
                b.getLocationLabel(), b.getReturnLabel(), b.getStartDate(), b.getEndDate(), b.getStartTime(), b.getEndTime(),
                b.getUnits(), b.getGuests(), b.getRooms(), b.getCustomerName(), b.getUnitPrice(), b.getTotalAmount(),
                b.getCurrency(), b.getOnlineAmount(), b.getOnlineCurrency(), b.getPartnerNote(), b.getCreatedAt(),
                checkoutUrl);
    }

    private PartnerBookingView toPartnerView(Booking b) {
        boolean contact = CONTACT_VISIBLE.contains(b.getStatus());
        return new PartnerBookingView(b.getId(), b.getReference(), b.getStatus(), b.getPaymentMethod(),
                b.getPaymentStatus(), b.getOfferType(), b.getOfferLabel(), b.getLocationLabel(), b.getReturnLabel(),
                b.getStartDate(),
                b.getEndDate(), b.getStartTime(), b.getEndTime(), b.getUnits(), b.getGuests(), b.getRooms(),
                b.getCustomerName(), contact ? b.getCustomerEmail() : null, contact ? b.getCustomerPhone() : null,
                b.getCustomerMessage(), b.getTotalAmount(), b.getCurrency(), b.getCommissionRate(), b.getCommissionAmount(),
                partnerAmount(b), b.getPartnerNote(), b.getCreatedAt(), b.getDecidedAt(), b.getSettledAt());
    }

    private BigDecimal partnerAmount(Booking b) {
        return b.getTotalAmount().subtract(b.getCommissionAmount());
    }

    private Booking requireCustomer(String reference, String token) {
        Booking b = bookingRepository.findByReference(reference == null ? "" : reference.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> ApiException.notFound("Réservation introuvable"));
        if (token == null || !java.security.MessageDigest.isEqual(token.getBytes(), b.getAccessToken().getBytes())) {
            throw ApiException.notFound("Réservation introuvable");
        }
        return b;
    }

    private Booking requireOwned(AuthPrincipal principal, Long id) {
        Long partnerId = requirePartner(principal);
        Booking b = bookingRepository.findById(id).orElseThrow(() -> ApiException.notFound("Réservation introuvable"));
        if (!b.getPartner().getId().equals(partnerId)) {
            throw ApiException.notFound("Réservation introuvable");
        }
        return b;
    }

    private Long requirePartner(AuthPrincipal principal) {
        if (principal == null || principal.partnerId() == null) {
            throw ApiException.badRequest("Compte partenaire requis");
        }
        return principal.partnerId();
    }

    private void requireStatus(Booking b, BookingStatus expected) {
        if (b.getStatus() != expected) {
            throw ApiException.badRequest("Action impossible pour une réservation " + label(b.getStatus()));
        }
    }


    private String publicUrl() {
        String url = properties.booking() == null ? null : properties.booking().publicUrl();
        return url == null ? "" : url.replaceAll("/+$", "");
    }

    private String newReference() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("TH-");
            for (int i = 0; i < 6; i++) {
                sb.append(REFERENCE_ALPHABET.charAt(random.nextInt(REFERENCE_ALPHABET.length())));
            }
            String ref = sb.toString();
            if (bookingRepository.findByReference(ref).isEmpty()) {
                return ref;
            }
        }
        throw new IllegalStateException("Impossible de générer une référence de réservation");
    }

    private byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        random.nextBytes(bytes);
        return bytes;
    }

    private ApiException offerNotFound() {
        return ApiException.notFound("Offre introuvable");
    }

    private static String clean(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String board(String board) {
        return switch (board) {
            case "ROOM_ONLY" -> "Logement seul";
            case "BREAKFAST" -> "Petit-déjeuner";
            case "HALF_BOARD" -> "Demi-pension";
            case "FULL_BOARD" -> "Pension complète";
            case "ALL_INCLUSIVE" -> "Tout inclus";
            default -> board;
        };
    }

    private static String label(BookingStatus status) {
        return switch (status) {
            case AWAITING_PAYMENT -> "en attente de paiement";
            case PENDING -> "en attente";
            case CONFIRMED -> "confirmée";
            case REJECTED -> "refusée";
            case CANCELLED -> "annulée";
            case COMPLETED -> "terminée";
        };
    }
}
