package tn.tunisieholidays.service.hotel;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.Hotel;
import tn.tunisieholidays.domain.HotelPhoto;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.RoomType;
import tn.tunisieholidays.dto.HotelDtos.PhotoView;
import tn.tunisieholidays.dto.HotelDtos.PublicHotel;
import tn.tunisieholidays.dto.HotelDtos.RoomOffer;
import tn.tunisieholidays.repository.HotelPhotoRepository;
import tn.tunisieholidays.repository.HotelRepository;
import tn.tunisieholidays.repository.RoomTypeRepository;
import tn.tunisieholidays.service.CurrencyService;
import tn.tunisieholidays.service.CurrencyService.Converter;
import tn.tunisieholidays.service.search.RatePricing;
import tn.tunisieholidays.service.search.Stays;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fiche hôtel publique : description, galerie et chambres disponibles avec leur prix pour les dates demandées.
 */
@Service
@RequiredArgsConstructor
public class HotelPublicService {

    private final HotelRepository hotelRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final HotelPhotoRepository photoRepository;
    private final Inventory inventory;
    private final CurrencyService currencyService;

    @Transactional(readOnly = true)
    public PublicHotel detail(Long id, LocalDate checkIn, LocalDate checkOut, int adults, int children, int rooms,
                              String currency) {
        Hotel hotel = hotelRepository.findDetailed(id).orElseThrow(() -> ApiException.notFound("Hôtel introuvable"));
        if (hotel.getStatus() != HotelStatus.PUBLISHED || hotel.getOwner() == null
                || hotel.getOwner().getStatus() != PartnerStatus.ACTIVE) {
            throw ApiException.notFound("Hôtel introuvable");
        }
        return build(hotel, checkIn, checkOut, adults, children, rooms, currency, false);
    }

    /**
     * Construit la fiche ; en aperçu, les chambres retirées de la vente sont aussi affichées.
     */
    public PublicHotel build(Hotel h, LocalDate checkIn, LocalDate checkOut, int adults, int children, int rooms,
                             String currency, boolean preview) {
        Converter converter = currencyService.converter(currency);
        boolean dated = checkIn != null && checkOut != null;
        int nights = dated ? Stays.nights(checkIn, checkOut) : 1;
        int roomCount = Math.max(1, Math.min(rooms, 9));
        int guests = Math.max(1, adults) + Math.max(0, children);
        List<RoomType> roomTypes = roomTypeRepository.findByHotelId(h.getId()).stream()
                .filter(r -> preview || (r.isActive() && r.getQuantity() > 0))
                .toList();
        Map<Long, Integer> free = dated ? inventory.freeRooms(roomTypes, checkIn, checkOut) : Map.of();
        List<HotelPhoto> photos = photoRepository.findByHotelId(h.getId());
        List<RoomOffer> offers = roomTypes.stream()
                .map(r -> {
                    BigDecimal stay = dated
                            ? RatePricing.total(r.getPrice(), r.getRatePeriods(), checkIn, nights)
                            : r.getPrice();
                    BigDecimal total = converter.convert(stay.multiply(BigDecimal.valueOf(roomCount)), r.getCurrency());
                    BigDecimal perNight = total.divide(BigDecimal.valueOf((long) nights * roomCount), 2, RoundingMode.HALF_UP);
                    List<String> roomPhotos = photos.stream()
                            .filter(p -> p.getRoomType() != null && p.getRoomType().getId().equals(r.getId()))
                            .map(HotelPhoto::getUrl).toList();
                    return new RoomOffer(r.getId(), r.getCategory(), r.getName(), r.getCapacity(), r.getBoard(),
                            r.isFreeCancellation(), r.getDescription(), r.getSizeM2(), roomPhotos,
                            dated ? free.getOrDefault(r.getId(), 0) : null,
                            r.getCapacity() * roomCount >= guests, perNight, total, converter.target());
                })
                .sorted(Comparator.comparing((RoomOffer o) -> !o.fits())
                        .thenComparing(o -> o.available() != null && o.available() < roomCount)
                        .thenComparing(RoomOffer::totalPrice))
                .toList();
        return new PublicHotel(h.getId(), h.getName(), h.getType(), h.getStars(), h.getDestination().getName(),
                h.getDestination().getSlug(), h.getAddress(), h.getLocationLabel(), h.getDescription(), h.getServices(),
                h.getPracticalInfo(), h.getCheckInTime(), h.getCheckOutTime(), h.getLatitude(), h.getLongitude(),
                h.getRating(), h.getReviewCount(), Set.copyOf(h.getAmenities()),
                photos.stream().map(p -> new PhotoView(p.getId(), p.getCategory(), p.getUrl(), p.getCaption(),
                        p.getSortOrder(), p.isMain(), p.getRoomType() == null ? null : p.getRoomType().getId())).toList(),
                offers, dated ? nights : null, preview, h.getStatus(), h.isFeatured());
    }
}
