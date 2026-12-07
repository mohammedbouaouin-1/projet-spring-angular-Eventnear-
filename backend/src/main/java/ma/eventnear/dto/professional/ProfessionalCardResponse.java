package ma.eventnear.dto.professional;

import ma.eventnear.domain.enums.VerificationStatus;

import java.math.BigDecimal;
import java.util.List;

public record ProfessionalCardResponse(
        Long id,
        String businessName,
        String description,
        Long primaryCityId,
        String primaryCityName,
        VerificationStatus verificationStatus,
        BigDecimal averageRating,
        Integer reviewCount,
        Boolean isDemo,
        BigDecimal startingPrice,
        String coverImageUrl,
        String secondaryImageUrl,
        List<String> categories,
        List<String> interventionCities
) {}
