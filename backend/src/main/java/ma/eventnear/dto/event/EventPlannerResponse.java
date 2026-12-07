package ma.eventnear.dto.event;

import ma.eventnear.dto.booking.BookingResponse;
import ma.eventnear.dto.quote.ProposalResponse;
import ma.eventnear.dto.quote.QuoteRequestResponse;

import java.math.BigDecimal;
import java.util.List;

public record EventPlannerResponse(
        EventResponse event,
        BudgetSummary budget,
        List<QuoteRequestResponse> quoteRequests,
        List<ProposalResponse> proposals,
        List<BookingResponse> bookings
) {
    public record BudgetSummary(
            BigDecimal totalBudget,
            BigDecimal confirmedAmount,
            BigDecimal pendingAmount,
            BigDecimal remainingBudget,
            BigDecimal usedPercentage,
            boolean overBudget,
            boolean atRisk
    ) {}
}
