package tn.tunisieholidays.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.dto.BookingDtos.AdminBookings;
import tn.tunisieholidays.dto.CatalogDtos.CurrencyView;
import tn.tunisieholidays.dto.CatalogDtos.DestinationRequest;
import tn.tunisieholidays.dto.CatalogDtos.DestinationView;
import tn.tunisieholidays.dto.CatalogDtos.RateUpdateRequest;
import tn.tunisieholidays.dto.OfferDtos.HotelRequest;
import tn.tunisieholidays.dto.OfferDtos.HotelView;
import tn.tunisieholidays.dto.PartnerDtos.PartnerStatusRequest;
import tn.tunisieholidays.dto.PartnerDtos.PartnerView;
import tn.tunisieholidays.dto.StatsDtos.AdminStats;
import tn.tunisieholidays.service.AdminService;
import tn.tunisieholidays.service.CurrencyService;
import tn.tunisieholidays.service.DestinationService;
import tn.tunisieholidays.service.booking.BookingService;
import tn.tunisieholidays.service.partner.HotelCatalogService;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final DestinationService destinationService;
    private final CurrencyService currencyService;
    private final HotelCatalogService hotelCatalogService;
    private final BookingService bookingService;
    private final tn.tunisieholidays.service.AuthService authService;
    private final tn.tunisieholidays.service.billing.SubscriptionService subscriptionService;

    @GetMapping("/bookings")
    public AdminBookings bookings() {
        return bookingService.adminBookings();
    }

    @PostMapping("/bookings/{id}/settle")
    public AdminBookings settleBooking(@PathVariable Long id) {
        bookingService.settle(id);
        return bookingService.adminBookings();
    }

    @GetMapping("/stats")
    public AdminStats stats() {
        return adminService.stats();
    }

    @GetMapping("/partners")
    public List<PartnerView> partners(@RequestParam(required = false) PartnerStatus status) {
        return adminService.partners(status);
    }

    @PatchMapping("/partners/{id}/status")
    public PartnerView updateStatus(@PathVariable Long id, @Valid @RequestBody PartnerStatusRequest request) {
        return adminService.updateStatus(id, request.status());
    }

    @PatchMapping("/partners/{id}/commission")
    public PartnerView setCommission(@PathVariable Long id,
                                     @Valid @RequestBody tn.tunisieholidays.dto.PartnerDtos.CommissionRequest request) {
        return adminService.setCommission(id, request.percent());
    }

    @GetMapping("/rentals")
    public List<tn.tunisieholidays.dto.PartnerDtos.AdminRentalView> rentals() {
        return adminService.rentals();
    }

    @PatchMapping("/rentals/{id}/featured")
    public void setRentalFeatured(@PathVariable Long id, @RequestBody tn.tunisieholidays.dto.PartnerDtos.FeaturedRequest request) {
        adminService.setRentalFeatured(id, request.featured());
    }

    @PatchMapping("/hotels/{id}/featured")
    public HotelView setHotelFeatured(@PathVariable Long id, @RequestBody tn.tunisieholidays.dto.PartnerDtos.FeaturedRequest request) {
        return adminService.setHotelFeatured(id, request.featured());
    }

    @PostMapping("/partners/{id}/impersonate")
    public tn.tunisieholidays.dto.AuthDtos.AuthResponse impersonate(
            @org.springframework.security.core.annotation.AuthenticationPrincipal tn.tunisieholidays.security.AuthPrincipal admin,
            @PathVariable Long id) {
        return authService.impersonate(admin, id);
    }

    @PostMapping("/partners/{id}/subscription")
    public PartnerView grantSubscription(@PathVariable Long id,
                                         @Valid @RequestBody tn.tunisieholidays.dto.BillingDtos.GrantRequest request) {
        return adminService.grantSubscription(id, request.days(), request.amount());
    }

    @GetMapping("/settings")
    public tn.tunisieholidays.dto.BillingDtos.PlatformSettingsView settings() {
        return subscriptionService.settingsView();
    }

    @PutMapping("/settings")
    public tn.tunisieholidays.dto.BillingDtos.PlatformSettingsView updateSettings(
            @Valid @RequestBody tn.tunisieholidays.dto.BillingDtos.PlatformSettingsRequest request) {
        return subscriptionService.updateSettings(request);
    }

    @PostMapping("/destinations")
    @ResponseStatus(HttpStatus.CREATED)
    public DestinationView createDestination(@Valid @RequestBody DestinationRequest request) {
        return destinationService.create(request);
    }

    @PutMapping("/destinations/{id}")
    public DestinationView updateDestination(@PathVariable Long id, @Valid @RequestBody DestinationRequest request) {
        return destinationService.update(id, request);
    }

    @PutMapping("/currencies/{code}")
    public CurrencyView updateRate(@PathVariable String code, @Valid @RequestBody RateUpdateRequest request) {
        return currencyService.updateRate(code, request.rateToTnd());
    }

    @GetMapping("/hotels")
    public List<HotelView> hotels(@RequestParam(required = false) String q) {
        return hotelCatalogService.search(q);
    }

    public record HotelAssignment(Long ownerId, tn.tunisieholidays.domain.HotelStatus status) {
    }

    @PatchMapping("/hotels/{id}/owner")
    public HotelView assignHotel(@PathVariable Long id, @RequestBody HotelAssignment request) {
        return hotelCatalogService.assign(id, request.ownerId(), request.status());
    }

    @PutMapping("/hotels/{id}")
    public HotelView updateHotel(@PathVariable Long id, @Valid @RequestBody HotelRequest request) {
        return hotelCatalogService.update(id, request);
    }
}
