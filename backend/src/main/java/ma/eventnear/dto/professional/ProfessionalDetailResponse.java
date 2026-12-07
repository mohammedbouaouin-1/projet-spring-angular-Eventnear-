package ma.eventnear.dto.professional;

import ma.eventnear.domain.entity.ProfessionalArea;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.enums.VerificationStatus;
import ma.eventnear.dto.review.ReviewResponse;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public record ProfessionalDetailResponse(
        Long id,
        String businessName,
        String description,
        Long primaryCityId,
        String primaryCityName,
        String address,
        String websiteUrl,
        String instagramHandle,
        String phone,
        VerificationStatus verificationStatus,
        BigDecimal averageRating,
        Integer reviewCount,
        Boolean isDemo,
        List<AreaResponse> areas,
        List<ServiceOfferingResponse> services,
        List<AvailabilityResponse> upcomingUnavailableDates,
        List<ReviewResponse> reviews
) {
    public record AreaResponse(
            Long cityId,
            String cityName,
            BigDecimal travelFee,
            String note
    ) {
        public static AreaResponse from(ProfessionalArea area) {
            return new AreaResponse(
                    area.getCity().getId(),
                    area.getCity().getName(),
                    area.getTravelFee(),
                    area.getNote()
            );
        }
    }

    public static ProfessionalDetailResponse from(
            ProfessionalProfile profile,
            List<ServiceOfferingResponse> services,
            List<AvailabilityResponse> availabilities,
            List<ReviewResponse> reviews
    ) {
        List<AreaResponse> areaResponses = new ArrayList<>();
        for (ProfessionalArea area : profile.getAreas()) {
            areaResponses.add(AreaResponse.from(area));
        }

        return new ProfessionalDetailResponse(
                profile.getId(),
                profile.getBusinessName(),
                profile.getDescription(),
                profile.getPrimaryCity().getId(),
                profile.getPrimaryCity().getName(),
                profile.getAddress(),
                profile.getWebsiteUrl(),
                profile.getInstagramHandle(),
                profile.getUser().getPhone(),
                profile.getVerificationStatus(),
                profile.getAverageRating(),
                profile.getReviewCount(),
                profile.getIsDemo(),
                areaResponses,
                services,
                availabilities,
                reviews
        );
    }
}
