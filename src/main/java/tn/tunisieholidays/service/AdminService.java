package tn.tunisieholidays.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.Partner;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.dto.PartnerDtos.PartnerView;
import tn.tunisieholidays.dto.StatsDtos.AdminStats;
import tn.tunisieholidays.repository.ClickEventRepository;
import tn.tunisieholidays.repository.PartnerRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final PartnerRepository partnerRepository;
    private final ClickEventRepository clickRepository;
    private final StatsService statsService;
    private final tn.tunisieholidays.service.billing.SubscriptionService subscriptionService;
    private final tn.tunisieholidays.repository.RentalOfferRepository rentalRepository;
    private final tn.tunisieholidays.repository.HotelRepository hotelRepository;

    @Transactional(readOnly = true)
    public List<PartnerView> partners(PartnerStatus status) {
        List<Partner> partners = status == null
                ? partnerRepository.findAllByOrderByCreatedAtDesc()
                : partnerRepository.findByStatusOrderByCreatedAtDesc(status);
        return partners.stream().map(PartnerView::of).toList();
    }

    @Transactional
    public PartnerView updateStatus(Long id, PartnerStatus status) {
        Partner partner = partnerRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Partenaire introuvable"));
        partner.setStatus(status == PartnerStatus.ACTIVE ? subscriptionService.statusOnActivation(partner) : status);
        return PartnerView.of(partnerRepository.save(partner));
    }

    @Transactional
    public PartnerView setCommission(Long id, java.math.BigDecimal percent) {
        Partner partner = partnerRepository.findById(id).orElseThrow(() -> ApiException.notFound("Partenaire introuvable"));
        partner.setCommissionRate(percent == null ? null
                : percent.divide(java.math.BigDecimal.valueOf(100), 4, java.math.RoundingMode.HALF_UP));
        return PartnerView.of(partner);
    }

    @Transactional(readOnly = true)
    public List<tn.tunisieholidays.dto.PartnerDtos.AdminRentalView> rentals() {
        return rentalRepository.findAllForAdmin().stream()
                .map(r -> new tn.tunisieholidays.dto.PartnerDtos.AdminRentalView(r.getId(), r.getTitle(), r.getType().name(),
                        r.getDestination().getName(), r.getPartner().getId(), r.getPartner().getName(), r.getPrice(),
                        r.getCurrency(), r.getImageUrl(), r.isActive(), r.isFeatured()))
                .toList();
    }

    @Transactional
    public void setRentalFeatured(Long id, boolean featured) {
        rentalRepository.findById(id).orElseThrow(() -> ApiException.notFound("Location introuvable")).setFeatured(featured);
    }

    @Transactional
    public tn.tunisieholidays.dto.OfferDtos.HotelView setHotelFeatured(Long id, boolean featured) {
        tn.tunisieholidays.domain.Hotel hotel = hotelRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Établissement introuvable"));
        hotel.setFeatured(featured);
        return tn.tunisieholidays.dto.OfferDtos.HotelView.of(hotel);
    }

    @Transactional
    public PartnerView grantSubscription(Long id, int days, java.math.BigDecimal amount) {
        return PartnerView.of(subscriptionService.grant(id, days, amount));
    }

    @Transactional(readOnly = true)
    public AdminStats stats() {
        return new AdminStats(
                partnerRepository.countByStatus(PartnerStatus.ACTIVE),
                partnerRepository.countByStatus(PartnerStatus.PENDING),
                clickRepository.countByCreatedAtAfter(StatsService.since30Days()),
                statsService.perDay(null),
                statsService.perType(null),
                statsService.perPartner().stream().limit(10).toList());
    }
}
