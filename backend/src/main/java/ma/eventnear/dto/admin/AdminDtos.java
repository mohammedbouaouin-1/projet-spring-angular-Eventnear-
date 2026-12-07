package ma.eventnear.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.EventType;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.enums.ModerationStatus;
import ma.eventnear.domain.enums.VerificationStatus;

import java.math.BigDecimal;

public final class AdminDtos {

    private AdminDtos() {}

    public record GlobalStatsResponse(
            long totalUsers,
            long totalOrganizers,
            long totalProfessionals,
            long pendingProfessionals,
            long verifiedProfessionals,
            long totalEvents,
            long totalBookings,
            long confirmedBookings,
            long totalReviews
    ) {}

    public record AdminProfessionalItem(
            Long id,
            String businessName,
            String ownerName,
            String ownerEmail,
            String primaryCityName,
            VerificationStatus verificationStatus,
            BigDecimal averageRating,
            Integer reviewCount
    ) {
        public static AdminProfessionalItem from(ProfessionalProfile p) {
            return new AdminProfessionalItem(
                    p.getId(),
                    p.getBusinessName(),
                    p.getUser().getFirstName() + " " + p.getUser().getLastName(),
                    p.getUser().getEmail(),
                    p.getPrimaryCity().getName(),
                    p.getVerificationStatus(),
                    p.getAverageRating(),
                    p.getReviewCount()
            );
        }
    }

    public record VerifyProfessionalRequest(
            @NotNull(message = "Le statut de vérification est obligatoire")
            VerificationStatus status
    ) {}

    public record ModerateReviewRequest(
            @NotNull(message = "Le statut de modération est obligatoire")
            ModerationStatus status,
            String reason
    ) {}

    public record AdminCityItem(Long id, String name, String region, Boolean active) {
        public static AdminCityItem from(City c) {
            return new AdminCityItem(c.getId(), c.getName(), c.getRegion(), c.getActive());
        }
    }

    public record AdminCategoryItem(Long id, String name, String slug, String icon, String description, Boolean active) {
        public static AdminCategoryItem from(Category c) {
            return new AdminCategoryItem(c.getId(), c.getName(), c.getSlug(), c.getIcon(), c.getDescription(), c.getActive());
        }
    }

    public record AdminEventTypeItem(Long id, String name, String slug, String description, Boolean active) {
        public static AdminEventTypeItem from(EventType t) {
            return new AdminEventTypeItem(t.getId(), t.getName(), t.getSlug(), t.getDescription(), t.getActive());
        }
    }

    public record CreateCityRequest(
            @NotBlank(message = "Le nom de la ville est obligatoire")
            String name,
            String region,
            Boolean active
    ) {}

    public record CreateCategoryRequest(
            @NotBlank(message = "Le nom de la catégorie est obligatoire")
            String name,
            String icon,
            String description
    ) {}

    public record CreateEventTypeRequest(
            @NotBlank(message = "Le nom du type d'événement est obligatoire")
            String name,
            String description
    ) {}
}
