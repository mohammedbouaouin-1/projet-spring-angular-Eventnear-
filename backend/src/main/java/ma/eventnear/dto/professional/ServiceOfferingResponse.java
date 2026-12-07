package ma.eventnear.dto.professional;

import ma.eventnear.domain.entity.ServiceImage;
import ma.eventnear.domain.entity.ServiceOffering;
import ma.eventnear.domain.enums.PriceType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public record ServiceOfferingResponse(
        Long id,
        Long categoryId,
        String categoryName,
        String title,
        String description,
        PriceType priceType,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Instant priceUpdatedAt,
        Boolean active,
        Boolean isDemo,
        List<ServiceImageResponse> images
) {
    public record ServiceImageResponse(
            Long id,
            String imageUrl,
            Integer displayOrder,
            Boolean isCover
    ) {
        public static ServiceImageResponse from(ServiceImage img) {
            return new ServiceImageResponse(img.getId(), img.getImageUrl(), img.getDisplayOrder(), img.getIsCover());
        }
    }

    public static ServiceOfferingResponse from(ServiceOffering service) {
        List<ServiceImageResponse> imageResponses = new ArrayList<>();
        for (ServiceImage image : service.getImages()) {
            imageResponses.add(ServiceImageResponse.from(image));
        }

        return new ServiceOfferingResponse(
                service.getId(),
                service.getCategory().getId(),
                service.getCategory().getName(),
                service.getTitle(),
                service.getDescription(),
                service.getPriceType(),
                service.getMinPrice(),
                service.getMaxPrice(),
                service.getPriceUpdatedAt(),
                service.getActive(),
                service.getIsDemo(),
                imageResponses
        );
    }
}
