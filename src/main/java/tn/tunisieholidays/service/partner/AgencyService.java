package tn.tunisieholidays.service.partner;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.Partner;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.PartnerType;
import tn.tunisieholidays.domain.RentalAgency;
import tn.tunisieholidays.dto.AgencyDtos.AgencyRequest;
import tn.tunisieholidays.dto.AgencyDtos.AgencyView;
import tn.tunisieholidays.repository.CarOfferRepository;
import tn.tunisieholidays.repository.PartnerRepository;
import tn.tunisieholidays.repository.RentalAgencyRepository;
import tn.tunisieholidays.security.AuthPrincipal;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AgencyService {

    private static final Set<PartnerType> ALLOWED = Set.of(PartnerType.CAR_RENTAL, PartnerType.AGENCY);

    private final RentalAgencyRepository repository;
    private final CarOfferRepository carOfferRepository;
    private final PartnerRepository partnerRepository;

    @Transactional(readOnly = true)
    public List<AgencyView> list(AuthPrincipal principal) {
        Long partnerId = partnerId(principal);
        return repository.findByPartnerId(partnerId).stream()
                .map(a -> AgencyView.of(a, carOfferRepository.countByAgencyId(a.getId())))
                .toList();
    }

    @Transactional
    public AgencyView create(AuthPrincipal principal, AgencyRequest request) {
        Partner partner = activePartner(principal);
        RentalAgency agency = new RentalAgency();
        agency.setPartner(partner);
        apply(agency, request);
        return AgencyView.of(repository.save(agency), 0);
    }

    @Transactional
    public AgencyView update(AuthPrincipal principal, Long id, AgencyRequest request) {
        RentalAgency agency = owned(principal, id);
        apply(agency, request);
        for (CarOffer offer : carOfferRepository.findByPartnerIdOrderByCreatedAtDesc(agency.getPartner().getId())) {
            if (offer.getAgency() != null && offer.getAgency().getId().equals(id)) {
                offer.setPickupCode(agency.getLocationCode());
                offer.setPickupLabel(agency.getLocationLabel());
            }
        }
        return AgencyView.of(repository.save(agency), carOfferRepository.countByAgencyId(id));
    }

    @Transactional
    public void delete(AuthPrincipal principal, Long id) {
        RentalAgency agency = owned(principal, id);
        if (carOfferRepository.countByAgencyId(id) > 0) {
            throw ApiException.conflict("Des véhicules sont rattachés à cette agence : supprimez-les ou rattachez-les à une autre agence d'abord");
        }
        repository.delete(agency);
    }

    private void apply(RentalAgency a, AgencyRequest r) {
        a.setName(r.name().trim());
        a.setLocationCode(r.locationCode());
        a.setLocationLabel(r.locationLabel().trim());
        a.setAddress(r.address());
        a.setPhone(r.phone());
        a.setOpeningHours(r.openingHours());
        a.setAirport(r.airport());
        a.setActive(r.active());
    }

    private RentalAgency owned(AuthPrincipal principal, Long id) {
        return repository.findOwned(id, partnerId(principal))
                .orElseThrow(() -> ApiException.notFound("Agence introuvable"));
    }

    private Long partnerId(AuthPrincipal principal) {
        if (principal.partnerId() == null) {
            throw ApiException.forbidden("Aucun compte partenaire associé");
        }
        return principal.partnerId();
    }

    private Partner activePartner(AuthPrincipal principal) {
        Partner partner = partnerRepository.findById(partnerId(principal))
                .orElseThrow(() -> ApiException.forbidden("Compte partenaire introuvable"));
        if (partner.getStatus() != PartnerStatus.ACTIVE && partner.getStatus() != PartnerStatus.VALIDATED) {
            throw ApiException.forbidden("Votre compte partenaire doit être validé avant d'ajouter une agence");
        }
        if (!ALLOWED.contains(partner.getType())) {
            throw ApiException.forbidden("Votre type de compte ne permet pas de gérer des agences de location");
        }
        return partner;
    }
}
