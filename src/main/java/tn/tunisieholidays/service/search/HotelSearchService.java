package tn.tunisieholidays.service.search;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.tunisieholidays.common.ApiException;
import tn.tunisieholidays.domain.Board;
import tn.tunisieholidays.domain.Hotel;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.HotelType;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.RoomCategory;
import tn.tunisieholidays.domain.RoomType;
import tn.tunisieholidays.dto.SearchDtos.HotelOption;
import tn.tunisieholidays.dto.SearchDtos.HotelResult;
import tn.tunisieholidays.dto.SearchDtos.SearchResponse;
import tn.tunisieholidays.repository.HotelRepository;
import tn.tunisieholidays.repository.RoomTypeRepository;
import tn.tunisieholidays.service.CurrencyService.Converter;
import tn.tunisieholidays.service.CurrencyService;
import tn.tunisieholidays.service.DestinationService;
import tn.tunisieholidays.service.hotel.Inventory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HotelSearchService {

    public enum Sort { RECOMMENDED, PRICE, RATING, STARS }

    private final RoomTypeRepository roomTypeRepository;
    private final HotelRepository hotelRepository;
    private final DestinationService destinationService;
    private final CurrencyService currencyService;
    private final Inventory inventory;

    public record Criteria(String query, LocalDate checkIn, LocalDate checkOut, int adults, int children, int rooms,
                           String currency, Set<Integer> stars, Set<Board> boards, Set<HotelType> types,
                           Set<String> amenities, BigDecimal maxPricePerNight, boolean freeCancellationOnly,
                           Long hotelId, Set<RoomCategory> roomCategories, Sort sort, Category category) {
    }

    /**
     * Rubrique recherchée : hôtels (toutes formes sauf maisons d'hôtes) ou maisons d'hôtes.
     */
    public enum Category {
        HOTEL, GUEST_HOUSE;

        boolean accepts(HotelType type) {
            return (type == HotelType.DAR) == (this == GUEST_HOUSE);
        }
    }

    @Transactional(readOnly = true)
    public SearchResponse<HotelResult> search(Criteria c) {
        int nights = Stays.nights(c.checkIn(), c.checkOut());
        if (c.adults() < 1 || c.rooms() < 1 || c.rooms() > 9 || c.children() < 0) {
            throw ApiException.badRequest("Nombre de voyageurs ou de chambres invalide");
        }
        Converter converter = currencyService.converter(c.currency());
        int guests = c.adults() + c.children();
        List<RoomType> roomTypes = loadRoomTypes(c);
        Map<Long, Integer> free = inventory.freeRooms(roomTypes, c.checkIn(), c.checkOut());

        Map<Hotel, List<HotelOption>> byHotel = new LinkedHashMap<>();
        for (RoomType r : roomTypes) {
            if (r.getCapacity() * c.rooms() < guests || free.getOrDefault(r.getId(), 0) < c.rooms()) {
                continue;
            }
            if (c.roomCategories() != null && !c.roomCategories().isEmpty() && !c.roomCategories().contains(r.getCategory())) {
                continue;
            }
            if (c.boards() != null && !c.boards().isEmpty() && !c.boards().contains(r.getBoard())) {
                continue;
            }
            if (c.freeCancellationOnly() && !r.isFreeCancellation()) {
                continue;
            }
            BigDecimal stay = RatePricing.total(r.getPrice(), r.getRatePeriods(), c.checkIn(), nights);
            BigDecimal total = converter.convert(stay.multiply(BigDecimal.valueOf(c.rooms())), r.getCurrency());
            BigDecimal perNight = total.divide(BigDecimal.valueOf((long) nights * c.rooms()), 2, RoundingMode.HALF_UP);
            byHotel.computeIfAbsent(r.getHotel(), h -> new ArrayList<>()).add(new HotelOption(r.getId(),
                    r.getHotel().getOwner().getName(), r.getBoard(), r.getName(), perNight, total, converter.target(),
                    r.isFreeCancellation(), "/reserver/HOTEL/" + r.getId(), r.getCategory(), r.getCapacity(),
                    free.getOrDefault(r.getId(), 0)));
        }

        List<HotelResult> results = new ArrayList<>();
        for (Map.Entry<Hotel, List<HotelOption>> e : byHotel.entrySet()) {
            Hotel h = e.getKey();
            if (c.stars() != null && !c.stars().isEmpty() && !c.stars().contains(h.getStars())) {
                continue;
            }
            if (c.types() != null && !c.types().isEmpty() && !c.types().contains(h.getType())) {
                continue;
            }
            if (c.hotelId() == null && c.category() != null && !c.category().accepts(h.getType())) {
                continue;
            }
            if (c.amenities() != null && !c.amenities().isEmpty() && !h.getAmenities().containsAll(c.amenities())) {
                continue;
            }
            List<HotelOption> options = e.getValue().stream().sorted(Comparator.comparing(HotelOption::totalPrice)).toList();
            HotelOption best = options.get(0);
            if (c.maxPricePerNight() != null && best.pricePerNight().compareTo(c.maxPricePerNight()) > 0) {
                continue;
            }
            results.add(new HotelResult(h.getId(), h.getName(), h.getType(), h.getStars(), h.getDestination().getName(),
                    h.getDestination().getSlug(), h.getLocationLabel(), h.getImageUrl(), h.getRating(),
                    h.getReviewCount(), Set.copyOf(h.getAmenities()), h.getLatitude(), h.getLongitude(), options,
                    best.totalPrice(), best.pricePerNight(), converter.target(), h.isFeatured()));
        }
        results.sort(comparator(c.sort() == null ? Sort.RECOMMENDED : c.sort()));
        return new SearchResponse<>(results, results.size(), converter.target(), nights, null, List.of("PARTNERS"));
    }

    private List<RoomType> loadRoomTypes(Criteria c) {
        Set<Long> hotelIds;
        if (c.hotelId() != null) {
            hotelIds = Set.of(c.hotelId());
        } else {
            List<Long> destinationIds = destinationService.resolveIds(c.query());
            if (destinationIds.isEmpty()) {
                List<Hotel> hotels = hotelRepository.search(c.query() == null ? "" : c.query().trim());
                hotelIds = hotels.stream().map(Hotel::getId).collect(Collectors.toSet());
            } else {
                hotelIds = Set.copyOf(hotelRepository.findPublishedIdsByDestinations(destinationIds));
            }
        }
        if (hotelIds.isEmpty()) {
            return List.of();
        }
        return roomTypeRepository.findBookable(hotelIds, HotelStatus.PUBLISHED, PartnerStatus.ACTIVE);
    }

    private Comparator<HotelResult> comparator(Sort sort) {
        Comparator<HotelResult> byPrice = Comparator.comparing(HotelResult::bestTotal);
        Comparator<HotelResult> byRating = Comparator.comparing(
                (HotelResult r) -> r.rating() == null ? BigDecimal.ZERO : r.rating()).reversed();
        return switch (sort) {
            case PRICE -> byPrice;
            case RATING -> byRating.thenComparing(byPrice);
            case STARS -> Comparator.comparingInt(HotelResult::stars).reversed().thenComparing(byPrice);
            case RECOMMENDED -> Comparator.comparing((HotelResult r) -> !r.featured()).thenComparingDouble((HotelResult r) ->
                    -(r.rating() == null ? 7.0 : r.rating().doubleValue()) * 10
                            + r.bestPerNight().doubleValue() / 50.0);
        };
    }
}
