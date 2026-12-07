package ma.eventnear.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.eventnear.dto.professional.AvailabilityRequest;
import ma.eventnear.dto.professional.AvailabilityResponse;
import ma.eventnear.dto.professional.ProStatsResponse;
import ma.eventnear.dto.professional.ProfessionalDetailResponse;
import ma.eventnear.dto.professional.ProfessionalProfileRequest;
import ma.eventnear.dto.professional.ServiceOfferingRequest;
import ma.eventnear.dto.professional.ServiceOfferingResponse;
import ma.eventnear.service.ProfessionalSpaceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/pro")
@RequiredArgsConstructor
public class ProfessionalSpaceController {

    private final ProfessionalSpaceService professionalSpaceService;

    @GetMapping("/stats")
    public ProStatsResponse getMyStats(Authentication auth) {
        return professionalSpaceService.getMyStats(auth.getName());
    }

    @GetMapping("/profile")
    public ProfessionalDetailResponse getMyProfile(Authentication auth) {
        return professionalSpaceService.getMyProfile(auth.getName());
    }

    @PutMapping("/profile")
    public ProfessionalDetailResponse upsertMyProfile(
            Authentication auth,
            @Valid @RequestBody ProfessionalProfileRequest request
    ) {
        return professionalSpaceService.upsertMyProfile(auth.getName(), request);
    }

    @GetMapping("/services")
    public List<ServiceOfferingResponse> listMyServices(Authentication auth) {
        return professionalSpaceService.listMyServices(auth.getName());
    }

    @PostMapping("/services")
    public ResponseEntity<ServiceOfferingResponse> createService(
            Authentication auth,
            @Valid @RequestBody ServiceOfferingRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(professionalSpaceService.createService(auth.getName(), request));
    }

    @PutMapping("/services/{serviceId}")
    public ServiceOfferingResponse updateService(
            Authentication auth,
            @PathVariable Long serviceId,
            @Valid @RequestBody ServiceOfferingRequest request
    ) {
        return professionalSpaceService.updateService(auth.getName(), serviceId, request);
    }

    @DeleteMapping("/services/{serviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteService(Authentication auth, @PathVariable Long serviceId) {
        professionalSpaceService.deleteService(auth.getName(), serviceId);
    }

    @PostMapping(value = "/services/{serviceId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ServiceOfferingResponse.ServiceImageResponse> uploadImage(
            Authentication auth,
            @PathVariable Long serviceId,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(professionalSpaceService.uploadServiceImage(auth.getName(), serviceId, file));
    }

    @DeleteMapping("/services/{serviceId}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteImage(
            Authentication auth,
            @PathVariable Long serviceId,
            @PathVariable Long imageId
    ) {
        professionalSpaceService.deleteServiceImage(auth.getName(), serviceId, imageId);
    }

    @GetMapping("/availabilities")
    public List<AvailabilityResponse> listAvailabilities(Authentication auth) {
        return professionalSpaceService.listMyAvailabilities(auth.getName());
    }

    @PostMapping("/availabilities")
    public ResponseEntity<AvailabilityResponse> blockDate(
            Authentication auth,
            @Valid @RequestBody AvailabilityRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(professionalSpaceService.blockDate(auth.getName(), request));
    }

    @DeleteMapping("/availabilities/{availabilityId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblockDate(Authentication auth, @PathVariable Long availabilityId) {
        professionalSpaceService.unblockDate(auth.getName(), availabilityId);
    }
}
