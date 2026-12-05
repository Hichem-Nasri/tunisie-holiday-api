package tn.tunisieholidays.web;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.tunisieholidays.dto.HotelDtos.PublicHotel;
import tn.tunisieholidays.service.hotel.HotelPublicService;

import java.time.LocalDate;

/**
 * Fiche hôtel publique avec les chambres disponibles pour un séjour.
 */
@RestController
@RequiredArgsConstructor
public class HotelController {

    private final HotelPublicService service;

    @GetMapping("/api/hotels/{id}")
    public PublicHotel detail(@PathVariable Long id,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
                              @RequestParam(defaultValue = "2") int adults,
                              @RequestParam(defaultValue = "0") int children,
                              @RequestParam(defaultValue = "1") int rooms,
                              @RequestParam(defaultValue = "TND") String currency) {
        return service.detail(id, checkIn, checkOut, adults, children, rooms, currency);
    }
}
