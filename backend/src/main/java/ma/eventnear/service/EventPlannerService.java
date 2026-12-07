package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.entity.Event;
import ma.eventnear.domain.entity.Proposal;
import ma.eventnear.domain.entity.QuoteRequest;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.dto.booking.BookingResponse;
import ma.eventnear.dto.event.EventPlannerResponse;
import ma.eventnear.dto.event.EventResponse;
import ma.eventnear.dto.quote.ProposalResponse;
import ma.eventnear.dto.quote.QuoteRequestResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.EventRepository;
import ma.eventnear.repository.ProposalRepository;
import ma.eventnear.repository.QuoteRequestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventPlannerService {

    private final ServiceSupport serviceSupport;
    private final EventRepository eventRepository;
    private final QuoteRequestRepository quoteRequestRepository;
    private final ProposalRepository proposalRepository;
    private final BookingRepository bookingRepository;
    private final QuoteAndBookingService quoteAndBookingService;

    public EventPlannerResponse getEventPlanner(String organizerEmail, Long eventId) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        Event event = eventRepository.findByIdAndOrganizerId(eventId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));

        List<QuoteRequestResponse> requests = new ArrayList<>();
        for (QuoteRequest request : quoteRequestRepository.findByEventIdOrderByCreatedAtDesc(event.getId())) {
            requests.add(QuoteRequestResponse.from(request));
        }

        List<ProposalResponse> proposals = new ArrayList<>();
        for (Proposal proposal : proposalRepository.findByQuoteRequestEventIdOrderByCreatedAtDesc(event.getId())) {
            proposals.add(ProposalResponse.from(proposal));
        }

        List<Booking> bookingEntities = bookingRepository.findByEventIdOrderByCreatedAtDesc(event.getId());
        List<BookingResponse> bookings = new ArrayList<>();
        for (Booking booking : bookingEntities) {
            bookings.add(quoteAndBookingService.toBookingResponse(booking));
        }

        EventPlannerResponse.BudgetSummary budget = computeBudget(event, bookingEntities);
        return new EventPlannerResponse(EventResponse.from(event), budget, requests, proposals, bookings);
    }

    private EventPlannerResponse.BudgetSummary computeBudget(Event event, List<Booking> bookings) {
        BigDecimal totalBudget = event.getTotalBudget();
        BigDecimal confirmedAmount = BigDecimal.ZERO;
        BigDecimal pendingAmount = BigDecimal.ZERO;

        for (Booking booking : bookings) {
            if (booking.getStatus() == BookingStatus.CONFIRMED || booking.getStatus() == BookingStatus.COMPLETED) {
                confirmedAmount = confirmedAmount.add(booking.getAgreedPrice());
            } else if (booking.getStatus() == BookingStatus.PENDING_CONFIRMATION) {
                pendingAmount = pendingAmount.add(booking.getAgreedPrice());
            }
        }

        BigDecimal remainingBudget = totalBudget.subtract(confirmedAmount);
        BigDecimal usedPercentage = BigDecimal.ZERO;
        if (totalBudget.compareTo(BigDecimal.ZERO) > 0) {
            usedPercentage = confirmedAmount
                    .multiply(BigDecimal.valueOf(100))
                    .divide(totalBudget, 2, RoundingMode.HALF_UP);
        }

        boolean overBudget = confirmedAmount.compareTo(totalBudget) > 0;
        boolean atRisk = confirmedAmount.add(pendingAmount).compareTo(totalBudget) > 0;

        return new EventPlannerResponse.BudgetSummary(
                totalBudget,
                confirmedAmount,
                pendingAmount,
                remainingBudget,
                usedPercentage,
                overBudget,
                atRisk
        );
    }
}
