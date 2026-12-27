package tn.tunisieholidays.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tn.tunisieholidays.domain.Board;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.HotelType;
import tn.tunisieholidays.domain.PhotoCategory;
import tn.tunisieholidays.domain.RatePeriod;
import tn.tunisieholidays.domain.RoomCategory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Contrats d'échange de la gestion hôtelière : fiche, photos, types de chambres, tarifs et disponibilités,
 * côté partenaire comme côté public.
 */
public final class HotelDtos {

    private static final String TIME = "^([01]\\d|2[0-3]):[0-5]\\d$";

    private HotelDtos() {
    }

    public record RatePeriodDto(@NotBlank @Size(max = 80) String name, @NotNull LocalDate startDate,
                                @NotNull LocalDate endDate, @NotNull @Positive BigDecimal price) {

        public RatePeriod toEntity() {
            return new RatePeriod(name, startDate, endDate, price);
        }

        public static RatePeriodDto of(RatePeriod p) {
            return new RatePeriodDto(p.getName(), p.getStartDate(), p.getEndDate(), p.getPrice());
        }
    }

    public record HotelForm(@NotBlank @Size(max = 180) String name,
                            @NotNull Long destinationId,
                            @NotNull HotelType type,
                            @Min(0) @Max(5) int stars,
                            @Size(max = 300) String address,
                            @Size(max = 200) String locationLabel,
                            @Size(max = 8000) String description,
                            @Size(max = 8000) String services,
                            @Size(max = 8000) String practicalInfo,
                            @Pattern(regexp = TIME) String checkInTime,
                            @Pattern(regexp = TIME) String checkOutTime,
                            Double latitude,
                            Double longitude,
                            Set<@Size(max = 60) String> amenities) {
    }

    public record PhotoView(Long id, PhotoCategory category, String url, String caption, int sortOrder, boolean main,
                            Long roomTypeId) {
    }

    public record PhotoUpdate(@NotNull PhotoCategory category, @Size(max = 200) String caption, Long roomTypeId) {
    }

    public record RoomTypeForm(@NotNull RoomCategory category,
                               @NotBlank @Size(max = 120) String name,
                               @Min(1) @Max(12) int capacity,
                               @Min(0) @Max(2000) int quantity,
                               @NotNull @Positive BigDecimal price,
                               @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
                               @NotNull Board board,
                               boolean freeCancellation,
                               @Size(max = 4000) String description,
                               @Min(1) @Max(1000) Integer sizeM2,
                               boolean active,
                               @Size(max = 60) List<@Valid RatePeriodDto> ratePeriods) {
    }

    public record RoomTypeView(Long id, RoomCategory category, String name, int capacity, int quantity,
                               BigDecimal price, String currency, Board board, boolean freeCancellation,
                               String description, Integer sizeM2, boolean active, List<RatePeriodDto> ratePeriods) {
    }

    /**
     * Mise en vente d'un type de chambre sur une plage de dates : nombre de chambres ouvertes (0 = fermé),
     * ou {@code null} pour revenir au stock habituel.
     */
    public record AvailabilityForm(@NotNull LocalDate from, @NotNull LocalDate to, @Min(0) @Max(2000) Integer available) {
    }

    public record AvailabilityDay(LocalDate day, int stock, Integer override, int booked, int free) {
    }

    public record PartnerHotelSummary(Long id, String name, String destination, HotelType type, int stars, HotelStatus status,
                                      String imageUrl, int photos, int roomTypes, int rooms) {
    }

    public record PartnerHotelView(Long id, String name, Long destinationId, String destination, HotelType type,
                                   int stars, String address, String locationLabel, String description,
                                   String services, String practicalInfo, String checkInTime, String checkOutTime,
                                   Double latitude, Double longitude, Set<String> amenities, HotelStatus status,
                                   String imageUrl, List<PhotoView> photos, List<RoomTypeView> roomTypes) {
    }

    /**
     * Chambre proposée sur la fiche publique : prix du séjour et disponibilité pour les dates demandées.
     */
    public record RoomOffer(Long roomTypeId, RoomCategory category, String name, int capacity, Board board,
                            boolean freeCancellation, String description, Integer sizeM2, List<String> photos,
                            Integer available, boolean fits, BigDecimal pricePerNight, BigDecimal totalPrice,
                            String currency) {
    }

    public record PublicHotel(Long id, String name, HotelType type, int stars, String destination,
                              String destinationSlug, String address, String locationLabel, String description,
                              String services, String practicalInfo, String checkInTime, String checkOutTime,
                              Double latitude, Double longitude, BigDecimal rating, int reviewCount,
                              Set<String> amenities, List<PhotoView> photos, List<RoomOffer> rooms, Integer nights,
                              boolean preview, HotelStatus status, boolean featured) {
    }
}
