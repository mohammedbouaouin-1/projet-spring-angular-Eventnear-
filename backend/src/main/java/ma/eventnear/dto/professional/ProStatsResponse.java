package ma.eventnear.dto.professional;

import java.math.BigDecimal;

public record ProStatsResponse(
        long totalServices,
        long receivedQuoteRequests,
        long sentProposals,
        long confirmedBookings,
        long completedBookings,
        BigDecimal averageRating,
        Integer reviewCount
) {}
