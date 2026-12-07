package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Availability;
import ma.eventnear.domain.entity.ProfessionalArea;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.entity.ServiceImage;
import ma.eventnear.domain.entity.ServiceOffering;
import ma.eventnear.domain.enums.PriceType;
import ma.eventnear.domain.enums.VerificationStatus;
import ma.eventnear.dto.professional.AvailabilityResponse;
import ma.eventnear.dto.professional.ProfessionalCardResponse;
import ma.eventnear.dto.professional.ProfessionalDetailResponse;
import ma.eventnear.dto.professional.ServiceOfferingResponse;
import ma.eventnear.dto.review.ReviewResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.AvailabilityRepository;
import ma.eventnear.repository.ProfessionalProfileRepository;
import ma.eventnear.repository.ServiceOfferingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfessionalSearchService {

    private static final double BUDGET_TOLERANCE = 0.20;
    private static final double PRIOR_REVIEW_COUNT = 3.0;
    private static final double PRIOR_AVERAGE_RATING = 3.5;

    private final ProfessionalProfileRepository profileRepository;
    private final ServiceOfferingRepository serviceRepository;
    private final AvailabilityRepository availabilityRepository;
    private final ReviewService reviewService;

    public List<ProfessionalCardResponse> search(
            Long cityId,
            Long categoryId,
            BigDecimal maxBudget,
            LocalDate eventDate,
            BigDecimal minRating,
            String query,
            String sortBy
    ) {
        String keyword = ServiceSupport.trimOrNull(query);
        if (keyword != null) {
            keyword = keyword.toLowerCase();
        }

        List<ProfessionalCardResponse> results = new ArrayList<>();
        for (ProfessionalProfile profile : profileRepository.findAll()) {
            if (!isPubliclyVisible(profile)) {
                continue;
            }
            if (cityId != null && !coversCity(profile, cityId)) {
                continue;
            }
            if (minRating != null && profile.getAverageRating().compareTo(minRating) < 0) {
                continue;
            }
            if (eventDate != null && availabilityRepository.existsByProfessionalIdAndUnavailableDate(profile.getId(), eventDate)) {
                continue;
            }

            List<ServiceOffering> activeServices = getActiveServices(profile);
            List<ServiceOffering> matchingServices = filterByCategory(activeServices, categoryId);
            if (categoryId != null && matchingServices.isEmpty()) {
                continue;
            }
            if (maxBudget != null && !fitsMaxBudget(matchingServices, maxBudget)) {
                continue;
            }
            if (keyword != null && !matchesKeyword(profile, matchingServices, keyword)) {
                continue;
            }

            int score = computeRelevanceScore(profile, matchingServices, activeServices, cityId, maxBudget, eventDate);
            results.add(toCard(profile, matchingServices, activeServices, score));
        }

        sortResults(results, sortBy);
        return results;
    }

    public ProfessionalDetailResponse getPublicDetail(Long professionalId) {
        ProfessionalProfile profile = profileRepository.findById(professionalId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Professionnel introuvable"));

        if (!isPubliclyVisible(profile)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Professionnel introuvable");
        }

        List<ServiceOfferingResponse> activeServices = new ArrayList<>();
        for (ServiceOffering service : serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profile.getId())) {
            if (Boolean.TRUE.equals(service.getActive())) {
                activeServices.add(ServiceOfferingResponse.from(service));
            }
        }

        List<Availability> blockedDates = availabilityRepository
                .findByProfessionalIdAndUnavailableDateGreaterThanEqualOrderByUnavailableDateAsc(
                        profile.getId(),
                        LocalDate.now()
                );
        List<AvailabilityResponse> upcomingUnavailable = new ArrayList<>();
        for (Availability availability : blockedDates) {
            upcomingUnavailable.add(AvailabilityResponse.publicFrom(availability));
        }

        List<ReviewResponse> reviews = reviewService.listPublishedForProfessional(profile.getId());
        return ProfessionalDetailResponse.from(profile, activeServices, upcomingUnavailable, reviews);
    }

    public ProfessionalCardResponse toCard(ProfessionalProfile profile) {
        List<ServiceOffering> activeServices = getActiveServices(profile);
        int score = computeRelevanceScore(profile, activeServices, activeServices, null, null, null);
        return toCard(profile, activeServices, activeServices, score);
    }

    private int computeRelevanceScore(
            ProfessionalProfile profile,
            List<ServiceOffering> matchingServices,
            List<ServiceOffering> allActiveServices,
            Long cityId,
            BigDecimal maxBudget,
            LocalDate eventDate
    ) {
        double total = computeGeoScore(profile, cityId)
                + computeBudgetScore(matchingServices, maxBudget)
                + computeAvailabilityScore(eventDate)
                + computeRatingScore(profile)
                + computeQualityScore(profile, allActiveServices);
        return (int) Math.min(100, Math.round(total));
    }

    private double computeGeoScore(ProfessionalProfile profile, Long cityId) {
        if (cityId == null) {
            return 15.0;
        }
        if (profile.getPrimaryCity().getId().equals(cityId)) {
            return 25.0;
        }
        return 18.0;
    }

    private double computeBudgetScore(List<ServiceOffering> services, BigDecimal maxBudget) {
        if (maxBudget == null) {
            return 15.0;
        }
        BigDecimal lowestPrice = findLowestPrice(services);
        if (lowestPrice == null) {
            return hasOnQuoteService(services) ? 12.0 : 0.0;
        }

        double price = lowestPrice.doubleValue();
        double budget = maxBudget.doubleValue();
        if (budget <= 0 || price <= budget) {
            return 25.0;
        }
        double overrunRatio = (price - budget) / budget;
        if (overrunRatio <= BUDGET_TOLERANCE) {
            return 25.0 * (1.0 - (overrunRatio / BUDGET_TOLERANCE));
        }
        return 0.0;
    }

    private double computeAvailabilityScore(LocalDate eventDate) {
        return eventDate != null ? 20.0 : 15.0;
    }

    private double computeRatingScore(ProfessionalProfile profile) {
        // Moyenne pondérée (lissage bayésien) pour éviter qu'un seul avis 5/5 surpasse de nombreux bons avis
        int reviewCount = profile.getReviewCount() != null ? profile.getReviewCount() : 0;
        double averageRating = profile.getAverageRating() != null ? profile.getAverageRating().doubleValue() : 0.0;
        double smoothedRating = ((reviewCount * averageRating) + (PRIOR_REVIEW_COUNT * PRIOR_AVERAGE_RATING))
                / (reviewCount + PRIOR_REVIEW_COUNT);
        return smoothedRating * 4.0;
    }

    private double computeQualityScore(ProfessionalProfile profile, List<ServiceOffering> activeServices) {
        double score = 0.0;
        if (profile.getVerificationStatus() == VerificationStatus.VERIFIED) {
            score += 6.0;
        }

        Instant sixMonthsAgo = Instant.now().minus(180, ChronoUnit.DAYS);
        boolean hasRecentPrice = false;
        int photoCount = 0;
        for (ServiceOffering service : activeServices) {
            if (service.getPriceUpdatedAt() != null && service.getPriceUpdatedAt().isAfter(sixMonthsAgo)) {
                hasRecentPrice = true;
            }
            photoCount += service.getImages().size();
        }

        if (photoCount >= 3 && hasRecentPrice) {
            score += 4.0;
        } else if (hasRecentPrice || photoCount >= 1) {
            score += 2.0;
        }
        return score;
    }

    private ProfessionalCardResponse toCard(
            ProfessionalProfile profile,
            List<ServiceOffering> pricedServices,
            List<ServiceOffering> allActiveServices,
            int relevanceScore
    ) {
        BigDecimal startingPrice = findLowestPrice(pricedServices);
        List<String> orderedImages = extractOrderedImageUrls(allActiveServices);
        String coverUrl = orderedImages.isEmpty() ? null : orderedImages.get(0);
        String secondaryUrl = orderedImages.size() > 1 ? orderedImages.get(1) : null;

        Set<String> categoryNames = new LinkedHashSet<>();
        for (ServiceOffering service : allActiveServices) {
            categoryNames.add(service.getCategory().getName());
        }
        List<String> categories = new ArrayList<>(categoryNames);
        Collections.sort(categories);

        Set<String> cities = new LinkedHashSet<>();
        cities.add(profile.getPrimaryCity().getName());
        for (ProfessionalArea area : profile.getAreas()) {
            cities.add(area.getCity().getName());
        }

        return new ProfessionalCardResponse(
                profile.getId(),
                profile.getBusinessName(),
                profile.getDescription(),
                profile.getPrimaryCity().getId(),
                profile.getPrimaryCity().getName(),
                profile.getVerificationStatus(),
                profile.getAverageRating(),
                profile.getReviewCount(),
                profile.getIsDemo(),
                startingPrice,
                coverUrl,
                secondaryUrl,
                categories,
                new ArrayList<>(cities),
                relevanceScore
        );
    }

    private boolean isPubliclyVisible(ProfessionalProfile profile) {
        return Boolean.TRUE.equals(profile.getUser().getActive())
                && profile.getVerificationStatus() != VerificationStatus.REJECTED;
    }

    private List<ServiceOffering> getActiveServices(ProfessionalProfile profile) {
        List<ServiceOffering> active = new ArrayList<>();
        for (ServiceOffering service : profile.getServices()) {
            if (Boolean.TRUE.equals(service.getActive())) {
                active.add(service);
            }
        }
        return active;
    }

    private List<ServiceOffering> filterByCategory(List<ServiceOffering> services, Long categoryId) {
        if (categoryId == null) {
            return services;
        }
        List<ServiceOffering> filtered = new ArrayList<>();
        for (ServiceOffering service : services) {
            if (service.getCategory().getId().equals(categoryId)) {
                filtered.add(service);
            }
        }
        return filtered;
    }

    private boolean fitsMaxBudget(List<ServiceOffering> services, BigDecimal maxBudget) {
        BigDecimal toleranceLimit = maxBudget.multiply(BigDecimal.valueOf(1.0 + BUDGET_TOLERANCE));
        for (ServiceOffering service : services) {
            if (service.getPriceType() == PriceType.ON_QUOTE) {
                return true;
            }
            if (service.getMinPrice() != null && service.getMinPrice().compareTo(toleranceLimit) <= 0) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal findLowestPrice(List<ServiceOffering> services) {
        BigDecimal lowest = null;
        for (ServiceOffering service : services) {
            BigDecimal price = service.getMinPrice();
            if (price != null && (lowest == null || price.compareTo(lowest) < 0)) {
                lowest = price;
            }
        }
        return lowest;
    }

    private boolean hasOnQuoteService(List<ServiceOffering> services) {
        for (ServiceOffering service : services) {
            if (service.getPriceType() == PriceType.ON_QUOTE) {
                return true;
            }
        }
        return false;
    }

    private List<String> extractOrderedImageUrls(List<ServiceOffering> services) {
        List<ServiceOffering> sortedServices = new ArrayList<>(services);
        sortedServices.sort(Comparator.comparing(ServiceOffering::getId));

        Set<String> urls = new LinkedHashSet<>();
        for (ServiceOffering service : sortedServices) {
            List<ServiceImage> sortedImages = new ArrayList<>(service.getImages());
            sortedImages.sort((a, b) -> {
                int coverOrder = Boolean.compare(Boolean.TRUE.equals(b.getIsCover()), Boolean.TRUE.equals(a.getIsCover()));
                if (coverOrder != 0) {
                    return coverOrder;
                }
                return Integer.compare(a.getDisplayOrder(), b.getDisplayOrder());
            });
            for (ServiceImage image : sortedImages) {
                urls.add(image.getImageUrl());
            }
        }
        return new ArrayList<>(urls);
    }

    private boolean coversCity(ProfessionalProfile profile, Long cityId) {
        if (profile.getPrimaryCity().getId().equals(cityId)) {
            return true;
        }
        for (ProfessionalArea area : profile.getAreas()) {
            if (area.getCity().getId().equals(cityId)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesKeyword(ProfessionalProfile profile, List<ServiceOffering> services, String keyword) {
        if (containsIgnoreCase(profile.getBusinessName(), keyword)
                || containsIgnoreCase(profile.getDescription(), keyword)) {
            return true;
        }
        for (ServiceOffering service : services) {
            if (containsIgnoreCase(service.getTitle(), keyword)
                    || containsIgnoreCase(service.getDescription(), keyword)
                    || containsIgnoreCase(service.getCategory().getName(), keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsIgnoreCase(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword);
    }

    private void sortResults(List<ProfessionalCardResponse> results, String sortBy) {
        if ("price_asc".equalsIgnoreCase(sortBy) || "price".equalsIgnoreCase(sortBy)) {
            results.sort((a, b) -> comparePrices(a.startingPrice(), b.startingPrice(), true));
        } else if ("price_desc".equalsIgnoreCase(sortBy)) {
            results.sort((a, b) -> comparePrices(a.startingPrice(), b.startingPrice(), false));
        } else if ("rating".equalsIgnoreCase(sortBy)) {
            results.sort((a, b) -> {
                int cmp = b.averageRating().compareTo(a.averageRating());
                if (cmp != 0) {
                    return cmp;
                }
                return Integer.compare(b.reviewCount(), a.reviewCount());
            });
        } else {
            results.sort((a, b) -> {
                int cmp = Integer.compare(b.relevanceScore(), a.relevanceScore());
                if (cmp != 0) {
                    return cmp;
                }
                cmp = b.averageRating().compareTo(a.averageRating());
                if (cmp != 0) {
                    return cmp;
                }
                return a.businessName().compareToIgnoreCase(b.businessName());
            });
        }
    }

    private int comparePrices(BigDecimal first, BigDecimal second, boolean ascending) {
        if (first == null && second == null) {
            return 0;
        }
        if (first == null) {
            return 1;
        }
        if (second == null) {
            return -1;
        }
        return ascending ? first.compareTo(second) : second.compareTo(first);
    }
}
