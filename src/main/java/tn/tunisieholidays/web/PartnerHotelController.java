package tn.tunisieholidays.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.PhotoCategory;
import tn.tunisieholidays.dto.HotelDtos.AvailabilityDay;
import tn.tunisieholidays.dto.HotelDtos.AvailabilityForm;
import tn.tunisieholidays.dto.HotelDtos.HotelForm;
import tn.tunisieholidays.dto.HotelDtos.PartnerHotelSummary;
import tn.tunisieholidays.dto.HotelDtos.PartnerHotelView;
import tn.tunisieholidays.dto.HotelDtos.PhotoUpdate;
import tn.tunisieholidays.dto.HotelDtos.PhotoView;
import tn.tunisieholidays.dto.HotelDtos.PublicHotel;
import tn.tunisieholidays.dto.HotelDtos.RoomTypeForm;
import tn.tunisieholidays.dto.HotelDtos.RoomTypeView;
import tn.tunisieholidays.security.AuthPrincipal;
import tn.tunisieholidays.service.hotel.HotelPartnerService;
import tn.tunisieholidays.service.hotel.HotelPartnerService.RoomDeletion;

import java.time.LocalDate;
import java.util.List;

/**
 * Espace hôtelier : fiches, photos, chambres, tarifs et disponibilités des établissements du partenaire connecté.
 */
@RestController
@RequestMapping("/api/partner/hotels")
@RequiredArgsConstructor
public class PartnerHotelController {

    private final HotelPartnerService service;

    public record StatusRequest(HotelStatus status) {
    }

    @GetMapping
    public List<PartnerHotelSummary> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return service.list(principal);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PartnerHotelView create(@AuthenticationPrincipal AuthPrincipal principal, @Valid @RequestBody HotelForm form) {
        return service.create(principal, form);
    }

    @GetMapping("/{id}")
    public PartnerHotelView get(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id) {
        return service.get(principal, id);
    }

    @PutMapping("/{id}")
    public PartnerHotelView update(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                   @Valid @RequestBody HotelForm form) {
        return service.update(principal, id, form);
    }

    @PatchMapping("/{id}/status")
    public PartnerHotelView status(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                   @RequestBody StatusRequest request) {
        return service.setStatus(principal, id, request.status());
    }

    @GetMapping("/{id}/preview")
    public PublicHotel preview(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
                               @RequestParam(defaultValue = "2") int adults,
                               @RequestParam(defaultValue = "0") int children,
                               @RequestParam(defaultValue = "1") int rooms,
                               @RequestParam(defaultValue = "TND") String currency) {
        return service.preview(principal, id, checkIn, checkOut, adults, children, rooms, currency);
    }

    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoView upload(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                            @RequestPart("file") MultipartFile file,
                            @RequestParam(defaultValue = "HOTEL") PhotoCategory category,
                            @RequestParam(required = false) String caption,
                            @RequestParam(required = false) Long roomTypeId) {
        return service.addPhoto(principal, id, file, category, caption, roomTypeId);
    }

    @PutMapping("/{id}/photos/{photoId}")
    public PhotoView updatePhoto(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                 @PathVariable Long photoId, @Valid @RequestBody PhotoUpdate update) {
        return service.updatePhoto(principal, id, photoId, update);
    }

    @PostMapping("/{id}/photos/{photoId}/main")
    public List<PhotoView> mainPhoto(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                     @PathVariable Long photoId) {
        return service.setMainPhoto(principal, id, photoId);
    }

    @PutMapping("/{id}/photos/order")
    public List<PhotoView> reorder(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                   @RequestBody List<Long> orderedIds) {
        return service.reorderPhotos(principal, id, orderedIds);
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    public List<PhotoView> deletePhoto(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                       @PathVariable Long photoId) {
        return service.deletePhoto(principal, id, photoId);
    }

    @PostMapping("/{id}/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomTypeView createRoom(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                   @Valid @RequestBody RoomTypeForm form) {
        return service.createRoom(principal, id, form);
    }

    @PutMapping("/{id}/rooms/{roomId}")
    public RoomTypeView updateRoom(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                   @PathVariable Long roomId, @Valid @RequestBody RoomTypeForm form) {
        return service.updateRoom(principal, id, roomId, form);
    }

    @DeleteMapping("/{id}/rooms/{roomId}")
    public RoomDeletion deleteRoom(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                   @PathVariable Long roomId) {
        return service.deleteRoom(principal, id, roomId);
    }

    @GetMapping("/{id}/rooms/{roomId}/availability")
    public List<AvailabilityDay> availability(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                              @PathVariable Long roomId,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.availability(principal, id, roomId, from, to);
    }

    @PutMapping("/{id}/rooms/{roomId}/availability")
    public List<AvailabilityDay> setAvailability(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable Long id,
                                                 @PathVariable Long roomId, @Valid @RequestBody AvailabilityForm form) {
        return service.setAvailability(principal, id, roomId, form);
    }
}
