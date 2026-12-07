package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.EventType;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.entity.Review;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.domain.enums.UserRole;
import ma.eventnear.domain.enums.VerificationStatus;
import ma.eventnear.dto.admin.AdminDtos.AdminCategoryItem;
import ma.eventnear.dto.admin.AdminDtos.AdminCityItem;
import ma.eventnear.dto.admin.AdminDtos.AdminEventTypeItem;
import ma.eventnear.dto.admin.AdminDtos.AdminProfessionalItem;
import ma.eventnear.dto.admin.AdminDtos.CreateCategoryRequest;
import ma.eventnear.dto.admin.AdminDtos.CreateCityRequest;
import ma.eventnear.dto.admin.AdminDtos.CreateEventTypeRequest;
import ma.eventnear.dto.admin.AdminDtos.GlobalStatsResponse;
import ma.eventnear.dto.admin.AdminDtos.ModerateReviewRequest;
import ma.eventnear.dto.auth.UserResponse;
import ma.eventnear.dto.review.ReviewResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.CategoryRepository;
import ma.eventnear.repository.CityRepository;
import ma.eventnear.repository.EventRepository;
import ma.eventnear.repository.EventTypeRepository;
import ma.eventnear.repository.ProfessionalProfileRepository;
import ma.eventnear.repository.ReviewRepository;
import ma.eventnear.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static ma.eventnear.service.ServiceSupport.toSlug;
import static ma.eventnear.service.ServiceSupport.trimOrNull;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final ServiceSupport serviceSupport;
    private final ProfessionalProfileRepository profileRepository;
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final CityRepository cityRepository;
    private final CategoryRepository categoryRepository;
    private final EventTypeRepository eventTypeRepository;
    private final ReviewService reviewService;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public GlobalStatsResponse getGlobalStats() {
        long confirmedOrCompleted = bookingRepository.countByStatus(BookingStatus.CONFIRMED)
                + bookingRepository.countByStatus(BookingStatus.COMPLETED);

        return new GlobalStatsResponse(
                userRepository.count(),
                userRepository.countByRole(UserRole.ORGANIZER),
                profileRepository.count(),
                profileRepository.countByVerificationStatus(VerificationStatus.PENDING),
                profileRepository.countByVerificationStatus(VerificationStatus.VERIFIED),
                eventRepository.count(),
                bookingRepository.count(),
                confirmedOrCompleted,
                reviewRepository.count()
        );
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        List<UserResponse> responses = new ArrayList<>();
        for (User user : userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))) {
            responses.add(UserResponse.from(user));
        }
        return responses;
    }

    @Transactional
    public UserResponse toggleUserActive(String adminEmail, Long userId) {
        User admin = serviceSupport.requireUser(adminEmail);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));

        if (admin.getId().equals(target.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vous ne pouvez pas désactiver votre propre compte");
        }

        target.setActive(!Boolean.TRUE.equals(target.getActive()));
        return UserResponse.from(userRepository.save(target));
    }

    @Transactional(readOnly = true)
    public List<AdminProfessionalItem> listProfessionals() {
        List<AdminProfessionalItem> responses = new ArrayList<>();
        for (ProfessionalProfile profile : profileRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))) {
            responses.add(AdminProfessionalItem.from(profile));
        }
        return responses;
    }

    @Transactional
    public AdminProfessionalItem verifyProfessional(String adminEmail, Long professionalId, VerificationStatus status) {
        User admin = serviceSupport.requireUser(adminEmail);
        ProfessionalProfile profile = profileRepository.findById(professionalId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profil professionnel introuvable"));

        profile.setVerificationStatus(status);
        profile.setVerifiedAt(status == VerificationStatus.VERIFIED ? Instant.now() : null);
        profile.setVerifiedByAdmin(admin);
        ProfessionalProfile saved = profileRepository.save(profile);

        String message = buildVerificationMessage(saved.getBusinessName(), status);
        notificationService.notify(saved.getUser(), "PROFILE_VERIFICATION", "Validation du profil", message, "PROFILE", saved.getId());

        return AdminProfessionalItem.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> listAllReviews() {
        List<ReviewResponse> responses = new ArrayList<>();
        for (Review review : reviewRepository.findAllByOrderByCreatedAtDesc()) {
            responses.add(ReviewResponse.from(review));
        }
        return responses;
    }

    @Transactional
    public ReviewResponse moderateReview(Long reviewId, ModerateReviewRequest request) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Avis introuvable"));

        review.setModerationStatus(request.status());
        review.setModerationReason(trimOrNull(request.reason()));
        Review saved = reviewRepository.save(review);

        reviewService.recalculateProfessionalRating(saved.getProfessional());
        return ReviewResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AdminCityItem> listCities() {
        List<AdminCityItem> responses = new ArrayList<>();
        for (City city : cityRepository.findAll(Sort.by("name"))) {
            responses.add(AdminCityItem.from(city));
        }
        return responses;
    }

    @Transactional
    public AdminCityItem createCity(CreateCityRequest request) {
        boolean isActive = request.active() != null ? request.active() : true;
        City city = cityRepository.save(City.builder()
                .name(request.name().trim())
                .region(trimOrNull(request.region()))
                .active(isActive)
                .build());
        return AdminCityItem.from(city);
    }

    @Transactional
    public AdminCityItem toggleCity(Long cityId) {
        City city = cityRepository.findById(cityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ville introuvable"));
        city.setActive(!Boolean.TRUE.equals(city.getActive()));
        return AdminCityItem.from(cityRepository.save(city));
    }

    @Transactional(readOnly = true)
    public List<AdminCategoryItem> listCategories() {
        List<AdminCategoryItem> responses = new ArrayList<>();
        for (Category category : categoryRepository.findAll(Sort.by("name"))) {
            responses.add(AdminCategoryItem.from(category));
        }
        return responses;
    }

    @Transactional
    public AdminCategoryItem createCategory(CreateCategoryRequest request) {
        Category category = categoryRepository.save(Category.builder()
                .name(request.name().trim())
                .slug(toSlug(request.name().trim()))
                .icon(trimOrNull(request.icon()))
                .description(trimOrNull(request.description()))
                .active(true)
                .build());
        return AdminCategoryItem.from(category);
    }

    @Transactional
    public AdminCategoryItem toggleCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Catégorie introuvable"));
        category.setActive(!Boolean.TRUE.equals(category.getActive()));
        return AdminCategoryItem.from(categoryRepository.save(category));
    }

    @Transactional(readOnly = true)
    public List<AdminEventTypeItem> listEventTypes() {
        List<AdminEventTypeItem> responses = new ArrayList<>();
        for (EventType eventType : eventTypeRepository.findAll(Sort.by("name"))) {
            responses.add(AdminEventTypeItem.from(eventType));
        }
        return responses;
    }

    @Transactional
    public AdminEventTypeItem createEventType(CreateEventTypeRequest request) {
        EventType eventType = eventTypeRepository.save(EventType.builder()
                .name(request.name().trim())
                .slug(toSlug(request.name().trim()))
                .description(trimOrNull(request.description()))
                .active(true)
                .build());
        return AdminEventTypeItem.from(eventType);
    }

    @Transactional
    public AdminEventTypeItem toggleEventType(Long eventTypeId) {
        EventType eventType = eventTypeRepository.findById(eventTypeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Type d'événement introuvable"));
        eventType.setActive(!Boolean.TRUE.equals(eventType.getActive()));
        return AdminEventTypeItem.from(eventTypeRepository.save(eventType));
    }

    private String buildVerificationMessage(String businessName, VerificationStatus status) {
        if (status == VerificationStatus.VERIFIED) {
            return "Votre profil professionnel « " + businessName + " » a été vérifié.";
        }
        String label = (status == VerificationStatus.REJECTED) ? "rejeté" : "en attente de validation";
        return "Le statut de votre profil professionnel « " + businessName + " » est désormais : " + label + ".";
    }
}
