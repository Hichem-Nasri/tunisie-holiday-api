package tn.tunisieholidays.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tn.tunisieholidays.domain.RentalAgency;

public final class AgencyDtos {

    private AgencyDtos() {
    }

    public record AgencyRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Pattern(regexp = "^[A-Z0-9-]{2,20}$") String locationCode,
            @NotBlank @Size(max = 150) String locationLabel,
            @Size(max = 300) String address,
            @Size(max = 40) String phone,
            @Size(max = 200) String openingHours,
            boolean airport,
            boolean active) {
    }

    public record AgencyView(Long id, String name, String locationCode, String locationLabel, String address,
                             String phone, String openingHours, boolean airport, boolean active, long vehicles) {

        public static AgencyView of(RentalAgency a, long vehicles) {
            return new AgencyView(a.getId(), a.getName(), a.getLocationCode(), a.getLocationLabel(), a.getAddress(),
                    a.getPhone(), a.getOpeningHours(), a.isAirport(), a.isActive(), vehicles);
        }
    }
}
