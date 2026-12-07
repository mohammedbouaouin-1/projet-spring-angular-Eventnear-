package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Availability;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.ProfessionalArea;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.entity.ServiceImage;
import ma.eventnear.domain.entity.ServiceOffering;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.AvailabilityStatus;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.domain.enums.PriceType;
import ma.eventnear.dto.professional.AvailabilityRequest;
import ma.eventnear.dto.professional.AvailabilityResponse;
import ma.eventnear.dto.professional.ProStatsResponse;
import ma.eventnear.dto.professional.ProfessionalDetailResponse;
import ma.eventnear.dto.professional.ProfessionalProfileRequest;
import ma.eventnear.dto.professional.ServiceOfferingRequest;
import ma.eventnear.dto.professional.ServiceOfferingResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.AvailabilityRepository;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.CategoryRepository;
import ma.eventnear.repository.CityRepository;
import ma.eventnear.repository.ProfessionalProfileRepository;
import ma.eventnear.repository.ProposalRepository;
import ma.eventnear.repository.QuoteRequestRepository;
import ma.eventnear.repository.ServiceImageRepository;
import ma.eventnear.repository.ServiceOfferingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static ma.eventnear.service.ServiceSupport.trimOrNull;

@Service
@RequiredArgsConstructor
public class ProfessionalSpaceService {

    private final ServiceSupport serviceSupport;
    private final CityRepository cityRepository;
    private final CategoryRepository categoryRepository;
    private final ProfessionalProfileRepository profileRepository;
    private final ServiceOfferingRepository serviceRepository;
    private final ServiceImageRepository imageRepository;
    private final AvailabilityRepository availabilityRepository;
    private final QuoteRequestRepository quoteRequestRepository;
    private final ProposalRepository proposalRepository;
    private final BookingRepository bookingRepository;
    private final FileStorageService fileStorageService;
    private final ReviewService reviewService;

    @Transactional(readOnly = true)
    public ProStatsResponse getMyStats(String email) {
        ProfessionalProfile pro = profileRepository.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profil professionnel introuvable"));

        return new ProStatsResponse(
                serviceRepository.countByProfessionalId(pro.getId()),
                quoteRequestRepository.countByProfessionalId(pro.getId()),
                proposalRepository.countByProfessionalId(pro.getId()),
                bookingRepository.countByProfessionalIdAndStatus(pro.getId(), BookingStatus.CONFIRMED),
                bookingRepository.countByProfessionalIdAndStatus(pro.getId(), BookingStatus.COMPLETED),
                pro.getAverageRating(),
                pro.getReviewCount()
        );
    }

    @Transactional(readOnly = true)
    public ProfessionalDetailResponse getMyProfile(String email) {
        return toDetailResponse(requireProfileByEmail(email));
    }

    @Transactional
    public ProfessionalDetailResponse upsertMyProfile(String email, ProfessionalProfileRequest request) {
        User user = serviceSupport.requireUser(email);
        City primaryCity = cityRepository.findById(request.primaryCityId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ville principale introuvable"));

        ProfessionalProfile profile = profileRepository.findByUserId(user.getId())
                .orElseGet(() -> ProfessionalProfile.builder().user(user).build());

        profile.setBusinessName(request.businessName().trim());
        profile.setDescription(trimOrNull(request.description()));
        profile.setPrimaryCity(primaryCity);
        profile.setAddress(trimOrNull(request.address()));
        profile.setWebsiteUrl(trimOrNull(request.websiteUrl()));
        profile.setInstagramHandle(trimOrNull(request.instagramHandle()));

        profile = profileRepository.save(profile);
        replaceInterventionAreas(profile, request.areas());

        ProfessionalProfile saved = profileRepository.save(profile);
        return toDetailResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ServiceOfferingResponse> listMyServices(String email) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        List<ServiceOfferingResponse> responses = new ArrayList<>();
        for (ServiceOffering service : serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profile.getId())) {
            responses.add(ServiceOfferingResponse.from(service));
        }
        return responses;
    }

    @Transactional
    public ServiceOfferingResponse createService(String email, ServiceOfferingRequest request) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        validatePricing(request.priceType(), request.minPrice(), request.maxPrice());

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Catégorie introuvable"));

        boolean isActive = request.active() != null ? request.active() : true;
        ServiceOffering service = ServiceOffering.builder()
                .professional(profile)
                .category(category)
                .title(request.title().trim())
                .description(trimOrNull(request.description()))
                .priceType(request.priceType())
                .minPrice(resolvePrice(request.priceType(), request.minPrice()))
                .maxPrice(resolvePrice(request.priceType(), request.maxPrice()))
                .priceUpdatedAt(Instant.now())
                .active(isActive)
                .build();

        return ServiceOfferingResponse.from(serviceRepository.save(service));
    }

    @Transactional
    public ServiceOfferingResponse updateService(String email, Long serviceId, ServiceOfferingRequest request) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        validatePricing(request.priceType(), request.minPrice(), request.maxPrice());

        ServiceOffering service = requireMyService(serviceId, profile.getId());
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Catégorie introuvable"));

        BigDecimal newMin = resolvePrice(request.priceType(), request.minPrice());
        BigDecimal newMax = resolvePrice(request.priceType(), request.maxPrice());
        boolean priceChanged = hasPriceChanged(service, request.priceType(), newMin, newMax);

        service.setCategory(category);
        service.setTitle(request.title().trim());
        service.setDescription(trimOrNull(request.description()));
        service.setPriceType(request.priceType());
        service.setMinPrice(newMin);
        service.setMaxPrice(newMax);
        if (priceChanged) {
            service.setPriceUpdatedAt(Instant.now());
        }
        if (request.active() != null) {
            service.setActive(request.active());
        }

        return ServiceOfferingResponse.from(serviceRepository.save(service));
    }

    @Transactional
    public void deleteService(String email, Long serviceId) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        ServiceOffering service = requireMyService(serviceId, profile.getId());

        for (ServiceImage image : service.getImages()) {
            fileStorageService.deleteIfExists(image.getStorageKey());
        }
        serviceRepository.delete(service);
    }

    @Transactional
    public ServiceOfferingResponse.ServiceImageResponse uploadServiceImage(
            String email,
            Long serviceId,
            MultipartFile file
    ) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        ServiceOffering service = requireMyService(serviceId, profile.getId());

        FileStorageService.StoredFile stored = fileStorageService.storeServiceImage(file);
        boolean isFirst = service.getImages().isEmpty();

        ServiceImage image = ServiceImage.builder()
                .service(service)
                .imageUrl(stored.publicUrl())
                .storageKey(stored.storageKey())
                .displayOrder(service.getImages().size())
                .isCover(isFirst)
                .build();

        return ServiceOfferingResponse.ServiceImageResponse.from(imageRepository.save(image));
    }

    @Transactional
    public void deleteServiceImage(String email, Long serviceId, Long imageId) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        ServiceOffering service = requireMyService(serviceId, profile.getId());

        ServiceImage image = imageRepository.findByIdAndServiceId(imageId, service.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Image introuvable"));

        fileStorageService.deleteIfExists(image.getStorageKey());
        service.getImages().remove(image);
        imageRepository.delete(image);
    }

    @Transactional(readOnly = true)
    public List<AvailabilityResponse> listMyAvailabilities(String email) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        List<AvailabilityResponse> responses = new ArrayList<>();
        for (Availability availability : availabilityRepository.findByProfessionalIdOrderByUnavailableDateAsc(profile.getId())) {
            responses.add(AvailabilityResponse.from(availability));
        }
        return responses;
    }

    @Transactional
    public AvailabilityResponse blockDate(String email, AvailabilityRequest request) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        if (availabilityRepository.existsByProfessionalIdAndUnavailableDate(profile.getId(), request.unavailableDate())) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette date est déjà marquée comme indisponible");
        }

        Availability availability = Availability.builder()
                .professional(profile)
                .unavailableDate(request.unavailableDate())
                .status(AvailabilityStatus.BLOCKED_MANUAL)
                .note(trimOrNull(request.note()))
                .build();

        return AvailabilityResponse.from(availabilityRepository.save(availability));
    }

    @Transactional
    public void unblockDate(String email, Long availabilityId) {
        ProfessionalProfile profile = requireProfileByEmail(email);
        Availability availability = availabilityRepository.findByIdAndProfessionalId(availabilityId, profile.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Indisponibilité introuvable"));

        if (availability.getStatus() == AvailabilityStatus.BOOKED) {
            throw new ApiException(HttpStatus.CONFLICT, "Impossible de libérer une date liée à une réservation confirmée");
        }

        availabilityRepository.delete(availability);
    }

    private ProfessionalProfile requireProfileByEmail(String email) {
        return profileRepository.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Veuillez d'abord compléter votre profil professionnel"));
    }

    private ServiceOffering requireMyService(Long serviceId, Long profileId) {
        return serviceRepository.findByIdAndProfessionalId(serviceId, profileId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Prestation introuvable"));
    }

    private void replaceInterventionAreas(ProfessionalProfile profile, List<ProfessionalProfileRequest.AreaRequest> areas) {
        // On vide et on flush avant d'insérer pour respecter la contrainte d'unicité (professional_id, city_id)
        profile.getAreas().clear();
        profileRepository.flush();

        if (areas == null) {
            return;
        }
        Set<Long> seenCities = new HashSet<>();
        for (ProfessionalProfileRequest.AreaRequest areaRequest : areas) {
            if (!seenCities.add(areaRequest.cityId())) {
                continue;
            }
            City areaCity = cityRepository.findById(areaRequest.cityId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ville de zone introuvable"));

            profile.getAreas().add(ProfessionalArea.builder()
                    .professional(profile)
                    .city(areaCity)
                    .travelFee(areaRequest.travelFee())
                    .note(trimOrNull(areaRequest.note()))
                    .build());
        }
    }

    private ProfessionalDetailResponse toDetailResponse(ProfessionalProfile profile) {
        List<ServiceOfferingResponse> services = new ArrayList<>();
        for (ServiceOffering service : serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profile.getId())) {
            services.add(ServiceOfferingResponse.from(service));
        }

        List<Availability> upcomingDates = availabilityRepository
                .findByProfessionalIdAndUnavailableDateGreaterThanEqualOrderByUnavailableDateAsc(
                        profile.getId(),
                        LocalDate.now()
                );
        List<AvailabilityResponse> availabilities = new ArrayList<>();
        for (Availability availability : upcomingDates) {
            availabilities.add(AvailabilityResponse.from(availability));
        }

        return ProfessionalDetailResponse.from(
                profile,
                services,
                availabilities,
                reviewService.listPublishedForProfessional(profile.getId())
        );
    }

    private BigDecimal resolvePrice(PriceType priceType, BigDecimal value) {
        return priceType == PriceType.ON_QUOTE ? null : value;
    }

    private boolean hasPriceChanged(ServiceOffering service, PriceType newType, BigDecimal newMin, BigDecimal newMax) {
        return service.getPriceType() != newType
                || !Objects.equals(service.getMinPrice(), newMin)
                || !Objects.equals(service.getMaxPrice(), newMax);
    }

    private void validatePricing(PriceType priceType, BigDecimal minPrice, BigDecimal maxPrice) {
        if (priceType != PriceType.ON_QUOTE && minPrice == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Un tarif minimum est requis pour ce type de tarification");
        }
        if (minPrice != null && maxPrice != null && maxPrice.compareTo(minPrice) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le tarif maximum doit être supérieur ou égal au tarif minimum");
        }
    }
}
