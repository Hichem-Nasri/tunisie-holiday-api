package tn.tunisieholidays.service.hotel;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.tunisieholidays.domain.Booking;
import tn.tunisieholidays.domain.CarOffer;
import tn.tunisieholidays.domain.OfferType;
import tn.tunisieholidays.domain.RoomAvailability;
import tn.tunisieholidays.domain.RoomType;
import tn.tunisieholidays.repository.BookingRepository;
import tn.tunisieholidays.repository.RoomAvailabilityRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Calcul des disponibilités : chambres restantes par type et par nuit, véhicules restants par modèle,
 * en tenant compte des fermetures saisies par le partenaire et des réservations en cours.
 */
@Service
@RequiredArgsConstructor
public class Inventory {

    /**
     * Durée pendant laquelle une réservation en attente de paiement bloque le stock.
     */
    public static final Duration PAYMENT_HOLD = Duration.ofMinutes(30);

    private final BookingRepository bookingRepository;
    private final RoomAvailabilityRepository availabilityRepository;

    /**
     * Nombre minimal de chambres libres sur toutes les nuits du séjour, par type de chambre.
     */
    public Map<Long, Integer> freeRooms(Collection<RoomType> roomTypes, LocalDate checkIn, LocalDate checkOut) {
        Map<Long, Integer> result = new HashMap<>();
        if (roomTypes.isEmpty()) {
            return result;
        }
        List<Long> ids = roomTypes.stream().map(RoomType::getId).toList();
        Map<Long, Map<LocalDate, Integer>> overrides = new HashMap<>();
        for (RoomAvailability a : availabilityRepository.findInRange(ids, checkIn, checkOut)) {
            overrides.computeIfAbsent(a.getId().getRoomTypeId(), k -> new HashMap<>()).put(a.getId().getDay(), a.getAvailable());
        }
        Map<Long, Map<LocalDate, Integer>> booked = occupancy(OfferType.HOTEL, ids, checkIn, checkOut);
        for (RoomType r : roomTypes) {
            int min = Integer.MAX_VALUE;
            for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
                int capacity = overrides.getOrDefault(r.getId(), Map.of()).getOrDefault(night, r.getQuantity());
                int taken = booked.getOrDefault(r.getId(), Map.of()).getOrDefault(night, 0);
                min = Math.min(min, Math.max(0, capacity - taken));
            }
            result.put(r.getId(), min == Integer.MAX_VALUE ? 0 : min);
        }
        return result;
    }

    /**
     * Nombre minimal de véhicules libres sur la période de location, par offre.
     */
    public Map<Long, Integer> freeCars(Collection<CarOffer> cars, LocalDate from, LocalDate to) {
        Map<Long, Integer> capacities = new HashMap<>();
        cars.forEach(c -> capacities.put(c.getId(), c.getFleetSize()));
        return freeUnits(OfferType.CAR, capacities, from, to);
    }

    /**
     * Nombre minimal d'unités libres sur la période pour des offres dont on connaît la capacité (logements, etc.).
     */
    public Map<Long, Integer> freeUnits(OfferType type, Map<Long, Integer> capacities, LocalDate from, LocalDate to) {
        Map<Long, Integer> result = new HashMap<>();
        if (capacities.isEmpty()) {
            return result;
        }
        LocalDate end = to.isAfter(from) ? to : from.plusDays(1);
        Map<Long, Map<LocalDate, Integer>> booked = occupancy(type, List.copyOf(capacities.keySet()), from, end);
        capacities.forEach((id, capacity) -> {
            int maxTaken = booked.getOrDefault(id, Map.of()).values().stream().mapToInt(Integer::intValue).max().orElse(0);
            result.put(id, Math.max(0, capacity - maxTaken));
        });
        return result;
    }

    /**
     * Chambres réservées par nuit pour un type de chambre sur une plage de dates (fin exclue).
     */
    public Map<LocalDate, Integer> bookedPerNight(RoomType room, LocalDate from, LocalDate to) {
        return occupancy(OfferType.HOTEL, List.of(room.getId()), from, to).getOrDefault(room.getId(), Map.of());
    }

    private Map<Long, Map<LocalDate, Integer>> occupancy(OfferType type, List<Long> ids, LocalDate from, LocalDate to) {
        Map<Long, Map<LocalDate, Integer>> booked = new HashMap<>();
        List<Booking> bookings = bookingRepository.findOccupying(type, ids, from, to, Instant.now().minus(PAYMENT_HOLD));
        for (Booking b : bookings) {
            int units = type == OfferType.HOTEL ? (b.getRooms() == null ? 1 : b.getRooms()) : 1;
            LocalDate start = b.getStartDate().isBefore(from) ? from : b.getStartDate();
            LocalDate stop = b.getEndDate().isAfter(to) ? to : b.getEndDate();
            Map<LocalDate, Integer> days = booked.computeIfAbsent(b.getOfferId(), k -> new HashMap<>());
            for (LocalDate d = start; d.isBefore(stop); d = d.plusDays(1)) {
                days.merge(d, units, Integer::sum);
            }
        }
        return booked;
    }
}
