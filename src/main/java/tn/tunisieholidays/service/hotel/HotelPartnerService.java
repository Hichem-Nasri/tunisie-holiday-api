package tn.tunisieholidays.service.hotel;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.Booking;
import tn.tunisieholidays.domain.Hotel;
import tn.tunisieholidays.domain.HotelPhoto;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.domain.Partner;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.HotelType;
import tn.tunisieholidays.domain.PartnerType;
import tn.tunisieholidays.domain.PhotoCategory;
import tn.tunisieholidays.domain.RatePeriod;
import tn.tunisieholidays.domain.RoomAvailability;
import tn.tunisieholidays.domain.RoomType;
import tn.tunisieholidays.dto.HotelDtos.AvailabilityDay;
import tn.tunisieholidays.dto.HotelDtos.AvailabilityForm;
import tn.tunisieholidays.dto.HotelDtos.HotelForm;
import tn.tunisieholidays.dto.HotelDtos.PartnerHotelSummary;
import tn.tunisieholidays.dto.HotelDtos.PartnerHotelView;
import tn.tunisieholidays.dto.HotelDtos.PhotoUpdate;
import tn.tunisieholidays.dto.HotelDtos.PhotoView;
import tn.tunisieholidays.dto.HotelDtos.PublicHotel;
import tn.tunisieholidays.dto.HotelDtos.RatePeriodDto;
import tn.tunisieholidays.dto.HotelDtos.RoomTypeForm;
import tn.tunisieholidays.dto.HotelDtos.RoomTypeView;
import tn.tunisieholidays.repository.BookingRepository;
import tn.tunisieholidays.repository.HotelPhotoRepository;
import tn.tunisieholidays.repository.HotelRepository;
import tn.tunisieholidays.repository.PartnerRepository;
import tn.tunisieholidays.repository.RoomAvailabilityRepository;
import tn.tunisieholidays.repository.RoomTypeRepository;
import tn.tunisieholidays.security.AuthPrincipal;
import tn.tunisieholidays.service.DestinationService;
import tn.tunisieholidays.service.MediaStorage;
import tn.tunisieholidays.service.search.RatePricing;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gestion par un partenaire hôtelier de ses propres établissements. Chaque opération vérifie en base que l'hôtel,
 * la chambre ou la photo appartient au partenaire connecté : un partenaire ne peut ni lire ni modifier
 * l'établissement d'un autre, même en appelant l'API directement.
 */
@Service
@RequiredArgsConstructor
public class HotelPartnerService {

    private static final Set<PartnerType> HOTEL_MANAGERS = Set.of(PartnerType.HOTEL, PartnerType.AGENCY, PartnerType.HOST);
    private static final int MAX_PHOTOS = 60;
    private static final int MAX_AVAILABILITY_DAYS = 400;

    private final HotelRepository hotelRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final HotelPhotoRepository photoRepository;
    private final RoomAvailabilityRepository availabilityRepository;
    private final BookingRepository bookingRepository;
    private final PartnerRepository partnerRepository;
    private final DestinationService destinationService;
    private final MediaStorage mediaStorage;
    private final Inventory inventory;
    private final HotelPublicService publicService;

    @Transactional(readOnly = true)
    public List<PartnerHotelSummary> list(AuthPrincipal principal) {
        Partner partner = requireManager(principal);
        return hotelRepository.findByOwner(partner.getId()).stream().map(h -> {
            List<RoomType> rooms = roomTypeRepository.findByHotelId(h.getId());
            return new PartnerHotelSummary(h.getId(), h.getName(), h.getDestination().getName(), h.getType(), h.getStars(),
                    h.getStatus(), h.getImageUrl(), (int) photoRepository.countByHotelId(h.getId()), rooms.size(),
                    rooms.stream().filter(RoomType::isActive).mapToInt(RoomType::getQuantity).sum());
        }).toList();
    }

    @Transactional(readOnly = true)
    public PartnerHotelView get(AuthPrincipal principal, Long hotelId) {
        return toView(requireOwned(principal, hotelId));
    }

    @Transactional
    public PartnerHotelView create(AuthPrincipal principal, HotelForm form) {
        Partner partner = requireManager(principal);
        Hotel hotel = new Hotel();
        hotel.setOwner(partner);
        hotel.setStatus(HotelStatus.DRAFT);
        apply(hotel, form);
        return toView(hotelRepository.save(hotel));
    }

    @Transactional
    public PartnerHotelView update(AuthPrincipal principal, Long hotelId, HotelForm form) {
        Hotel hotel = requireOwned(principal, hotelId);
        apply(hotel, form);
        return toView(hotel);
    }

    /**
     * Publie ou repasse en brouillon une fiche. La publication exige un compte validé, au moins une photo
     * et une chambre active.
     */
    @Transactional
    public PartnerHotelView setStatus(AuthPrincipal principal, Long hotelId, HotelStatus status) {
        Hotel hotel = requireOwned(principal, hotelId);
        if (status == HotelStatus.PUBLISHED) {
            if (hotel.getOwner().getStatus() != PartnerStatus.ACTIVE && hotel.getOwner().getStatus() != PartnerStatus.VALIDATED) {
                throw ApiException.forbidden("Votre compte partenaire doit être validé avant de publier un hôtel");
            }
            if (photoRepository.countByHotelId(hotelId) == 0) {
                throw ApiException.badRequest("Ajoutez au moins une photo avant de publier");
            }
            if (roomTypeRepository.findByHotelId(hotelId).stream().noneMatch(r -> r.isActive() && r.getQuantity() > 0)) {
                throw ApiException.badRequest("Ajoutez au moins une chambre avec son tarif (onglet « Chambres et tarifs ») avant de publier");
            }
        }
        hotel.setStatus(status);
        return toView(hotel);
    }

    @Transactional(readOnly = true)
    public PublicHotel preview(AuthPrincipal principal, Long hotelId, LocalDate checkIn, LocalDate checkOut, int adults,
                               int children, int rooms, String currency) {
        Hotel hotel = requireOwned(principal, hotelId);
        return publicService.build(hotel, checkIn, checkOut, adults, children, rooms, currency, true);
    }

    @Transactional
    public PhotoView addPhoto(AuthPrincipal principal, Long hotelId, MultipartFile file, PhotoCategory category,
                              String caption, Long roomTypeId) {
        Hotel hotel = requireOwned(principal, hotelId);
        long count = photoRepository.countByHotelId(hotelId);
        if (count >= MAX_PHOTOS) {
            throw ApiException.badRequest("Au maximum " + MAX_PHOTOS + " photos par hôtel");
        }
        HotelPhoto photo = new HotelPhoto();
        photo.setHotel(hotel);
        photo.setCategory(category == null ? PhotoCategory.HOTEL : category);
        photo.setCaption(caption == null || caption.isBlank() ? null : caption.trim());
        photo.setRoomType(roomTypeId == null ? null : requireRoom(principal, hotelId, roomTypeId));
        photo.setSortOrder((int) count);
        photo.setMain(count == 0);
        photo.setUrl(mediaStorage.store(file));
        photoRepository.save(photo);
        if (photo.isMain()) {
            hotel.setImageUrl(photo.getUrl());
        }
        return toPhotoView(photo);
    }

    @Transactional
    public PhotoView updatePhoto(AuthPrincipal principal, Long hotelId, Long photoId, PhotoUpdate update) {
        HotelPhoto photo = requirePhoto(principal, hotelId, photoId);
        photo.setCategory(update.category());
        photo.setCaption(update.caption() == null || update.caption().isBlank() ? null : update.caption().trim());
        photo.setRoomType(update.roomTypeId() == null ? null : requireRoom(principal, hotelId, update.roomTypeId()));
        return toPhotoView(photo);
    }

    @Transactional
    public List<PhotoView> setMainPhoto(AuthPrincipal principal, Long hotelId, Long photoId) {
        HotelPhoto chosen = requirePhoto(principal, hotelId, photoId);
        for (HotelPhoto p : photoRepository.findByHotelId(hotelId)) {
            p.setMain(p.getId().equals(chosen.getId()));
        }
        chosen.getHotel().setImageUrl(chosen.getUrl());
        return photos(hotelId);
    }

    /**
     * Range les photos dans l'ordre des identifiants fournis ; les photos absentes de la liste passent à la fin.
     */
    @Transactional
    public List<PhotoView> reorderPhotos(AuthPrincipal principal, Long hotelId, List<Long> orderedIds) {
        requireOwned(principal, hotelId);
        List<HotelPhoto> all = photoRepository.findByHotelId(hotelId);
        Map<Long, Integer> rank = new HashMap<>();
        for (int i = 0; i < orderedIds.size(); i++) {
            rank.put(orderedIds.get(i), i);
        }
        for (HotelPhoto p : all) {
            p.setSortOrder(rank.getOrDefault(p.getId(), orderedIds.size() + p.getSortOrder()));
        }
        return photos(hotelId);
    }

    @Transactional
    public List<PhotoView> deletePhoto(AuthPrincipal principal, Long hotelId, Long photoId) {
        HotelPhoto photo = requirePhoto(principal, hotelId, photoId);
        Hotel hotel = photo.getHotel();
        boolean wasMain = photo.isMain();
        String url = photo.getUrl();
        photoRepository.delete(photo);
        photoRepository.flush();
        mediaStorage.delete(url);
        List<HotelPhoto> rest = photoRepository.findByHotelId(hotelId);
        if (wasMain) {
            rest.stream().findFirst().ifPresentOrElse(p -> {
                p.setMain(true);
                hotel.setImageUrl(p.getUrl());
            }, () -> hotel.setImageUrl(null));
        }
        return rest.stream().map(this::toPhotoView).toList();
    }

    @Transactional
    public RoomTypeView createRoom(AuthPrincipal principal, Long hotelId, RoomTypeForm form) {
        Hotel hotel = requireOwned(principal, hotelId);
        RoomType room = new RoomType();
        room.setHotel(hotel);
        applyRoom(room, form);
        return toRoomView(roomTypeRepository.save(room));
    }

    @Transactional
    public RoomTypeView updateRoom(AuthPrincipal principal, Long hotelId, Long roomId, RoomTypeForm form) {
        RoomType room = requireRoom(principal, hotelId, roomId);
        applyRoom(room, form);
        return toRoomView(room);
    }

    /**
     * Supprime un type de chambre sans réservation à venir ; sinon il est seulement retiré de la vente.
     */
    @Transactional
    public RoomDeletion deleteRoom(AuthPrincipal principal, Long hotelId, Long roomId) {
        RoomType room = requireRoom(principal, hotelId, roomId);
        boolean hasFuture = !bookingRepository.findOccupying(OfferType.HOTEL, List.of(roomId), LocalDate.now(),
                LocalDate.now().plusYears(5), java.time.Instant.EPOCH).isEmpty();
        if (hasFuture) {
            room.setActive(false);
            return new RoomDeletion(false, "Cette chambre a des réservations à venir : elle a été retirée de la vente au lieu d'être supprimée.");
        }
        roomTypeRepository.delete(room);
        return new RoomDeletion(true, null);
    }

    /**
     * Résultat d'une demande de suppression de chambre.
     */
    public record RoomDeletion(boolean deleted, String message) {
    }

    @Transactional
    public List<AvailabilityDay> setAvailability(AuthPrincipal principal, Long hotelId, Long roomId, AvailabilityForm form) {
        RoomType room = requireRoom(principal, hotelId, roomId);
        validateRange(form.from(), form.to());
        availabilityRepository.deleteRange(roomId, form.from(), form.to());
        availabilityRepository.flush();
        if (form.available() != null) {
            List<RoomAvailability> rows = new ArrayList<>();
            for (LocalDate d = form.from(); !d.isAfter(form.to()); d = d.plusDays(1)) {
                rows.add(new RoomAvailability(new RoomAvailability.Key(roomId, d), form.available()));
            }
            availabilityRepository.saveAll(rows);
            availabilityRepository.flush();
        }
        return calendar(room, form.from(), form.to());
    }

    @Transactional(readOnly = true)
    public List<AvailabilityDay> availability(AuthPrincipal principal, Long hotelId, Long roomId, LocalDate from, LocalDate to) {
        RoomType room = requireRoom(principal, hotelId, roomId);
        validateRange(from, to);
        return calendar(room, from, to);
    }

    @Transactional(readOnly = true)
    public List<Booking> hotelBookings(AuthPrincipal principal, Long hotelId) {
        requireOwned(principal, hotelId);
        List<Long> ids = roomTypeRepository.findByHotelId(hotelId).stream().map(RoomType::getId).toList();
        return ids.isEmpty() ? List.of() : bookingRepository.findByOffers(OfferType.HOTEL, ids);
    }

    private List<AvailabilityDay> calendar(RoomType room, LocalDate from, LocalDate to) {
        LocalDate end = to.plusDays(1);
        Map<LocalDate, Integer> overrides = new HashMap<>();
        for (RoomAvailability a : availabilityRepository.findInRange(List.of(room.getId()), from, end)) {
            overrides.put(a.getId().getDay(), a.getAvailable());
        }
        Map<LocalDate, Integer> booked = inventory.bookedPerNight(room, from, end);
        List<AvailabilityDay> days = new ArrayList<>();
        for (LocalDate d = from; d.isBefore(end); d = d.plusDays(1)) {
            Integer override = overrides.get(d);
            int open = override == null ? room.getQuantity() : override;
            int taken = booked.getOrDefault(d, 0);
            days.add(new AvailabilityDay(d, room.getQuantity(), override, taken, Math.max(0, open - taken)));
        }
        return days;
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw ApiException.badRequest("Plage de dates invalide");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_AVAILABILITY_DAYS) {
            throw ApiException.badRequest("Plage limitée à " + MAX_AVAILABILITY_DAYS + " jours");
        }
    }

    private void apply(Hotel h, HotelForm f) {
        if (h.getOwner() != null && h.getOwner().getType() == PartnerType.HOST && f.type() != HotelType.DAR) {
            throw ApiException.badRequest("Votre compte propriétaire permet de gérer des maisons d'hôtes uniquement");
        }
        if (f.type() != HotelType.DAR && f.stars() < 1) {
            throw ApiException.badRequest("Indiquez la catégorie de l'hôtel (1 à 5 étoiles)");
        }
        h.setName(f.name().trim());
        h.setDestination(destinationService.require(f.destinationId()));
        h.setType(f.type());
        h.setStars(f.type() == HotelType.DAR ? 0 : f.stars());
        h.setAddress(blankToNull(f.address()));
        h.setLocationLabel(blankToNull(f.locationLabel()));
        h.setDescription(blankToNull(f.description()));
        h.setServices(blankToNull(f.services()));
        h.setPracticalInfo(blankToNull(f.practicalInfo()));
        h.setCheckInTime(blankToNull(f.checkInTime()));
        h.setCheckOutTime(blankToNull(f.checkOutTime()));
        h.setLatitude(f.latitude());
        h.setLongitude(f.longitude());
        h.getAmenities().clear();
        if (f.amenities() != null) {
            h.getAmenities().addAll(new HashSet<>(f.amenities()));
        }
    }

    private void applyRoom(RoomType r, RoomTypeForm f) {
        List<RatePeriod> periods = RatePricing.validate(f.ratePeriods() == null ? List.of()
                : f.ratePeriods().stream().map(RatePeriodDto::toEntity).toList());
        r.setCategory(f.category());
        r.setName(f.name().trim());
        r.setCapacity(f.capacity());
        r.setQuantity(f.quantity());
        r.setPrice(f.price());
        r.setCurrency(f.currency());
        r.setBoard(f.board());
        r.setFreeCancellation(f.freeCancellation());
        r.setDescription(blankToNull(f.description()));
        r.setSizeM2(f.sizeM2());
        r.setActive(f.active());
        r.getRatePeriods().clear();
        r.getRatePeriods().addAll(periods);
    }

    private PartnerHotelView toView(Hotel h) {
        return new PartnerHotelView(h.getId(), h.getName(), h.getDestination().getId(), h.getDestination().getName(),
                h.getType(), h.getStars(), h.getAddress(), h.getLocationLabel(), h.getDescription(), h.getServices(),
                h.getPracticalInfo(), h.getCheckInTime(), h.getCheckOutTime(), h.getLatitude(), h.getLongitude(),
                Set.copyOf(h.getAmenities()), h.getStatus(), h.getImageUrl(), photos(h.getId()),
                h.getId() == null ? List.of() : roomTypeRepository.findByHotelId(h.getId()).stream().map(this::toRoomView).toList());
    }

    private List<PhotoView> photos(Long hotelId) {
        return hotelId == null ? List.of() : photoRepository.findByHotelId(hotelId).stream().map(this::toPhotoView).toList();
    }

    private PhotoView toPhotoView(HotelPhoto p) {
        return new PhotoView(p.getId(), p.getCategory(), p.getUrl(), p.getCaption(), p.getSortOrder(), p.isMain(),
                p.getRoomType() == null ? null : p.getRoomType().getId());
    }

    private RoomTypeView toRoomView(RoomType r) {
        return new RoomTypeView(r.getId(), r.getCategory(), r.getName(), r.getCapacity(), r.getQuantity(), r.getPrice(),
                r.getCurrency(), r.getBoard(), r.isFreeCancellation(), r.getDescription(), r.getSizeM2(), r.isActive(),
                r.getRatePeriods().stream().map(RatePeriodDto::of).toList());
    }

    private Partner requireManager(AuthPrincipal principal) {
        if (principal == null || principal.partnerId() == null) {
            throw ApiException.forbidden("Compte partenaire requis");
        }
        Partner partner = partnerRepository.findById(principal.partnerId())
                .orElseThrow(() -> ApiException.forbidden("Compte partenaire requis"));
        if (!HOTEL_MANAGERS.contains(partner.getType())) {
            throw ApiException.forbidden("La gestion d'hôtels et de maisons d'hôtes est réservée aux hôteliers, aux agences et aux propriétaires");
        }
        return partner;
    }

    private Hotel requireOwned(AuthPrincipal principal, Long hotelId) {
        Partner partner = requireManager(principal);
        return hotelRepository.findOwned(hotelId, partner.getId())
                .orElseThrow(() -> ApiException.notFound("Hôtel introuvable"));
    }

    private RoomType requireRoom(AuthPrincipal principal, Long hotelId, Long roomId) {
        Partner partner = requireManager(principal);
        return roomTypeRepository.findOwned(roomId, hotelId, partner.getId())
                .orElseThrow(() -> ApiException.notFound("Chambre introuvable"));
    }

    private HotelPhoto requirePhoto(AuthPrincipal principal, Long hotelId, Long photoId) {
        requireOwned(principal, hotelId);
        HotelPhoto photo = photoRepository.findById(photoId).orElseThrow(() -> ApiException.notFound("Photo introuvable"));
        if (!photo.getHotel().getId().equals(hotelId)) {
            throw ApiException.notFound("Photo introuvable");
        }
        return photo;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
