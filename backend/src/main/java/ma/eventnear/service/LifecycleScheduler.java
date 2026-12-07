package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.entity.BookingStatusHistory;
import ma.eventnear.domain.entity.EventService;
import ma.eventnear.domain.entity.Proposal;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.domain.enums.ProposalStatus;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.BookingStatusHistoryRepository;
import ma.eventnear.repository.ProposalRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class LifecycleScheduler {

    private final ProposalRepository proposalRepository;
    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository historyRepository;
    private final QuoteAndBookingService quoteAndBookingService;
    private final NotificationService notificationService;

    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void runDailyLifecycleTransitions() {
        LocalDate today = LocalDate.now();
        int expiredProposals = expireOverdueProposals(today);
        int completedBookings = completePastBookings(today);

        if (expiredProposals > 0 || completedBookings > 0) {
            log.info(
                    "Transitions automatiques terminées : {} proposition(s) expirée(s), {} réservation(s) clôturée(s).",
                    expiredProposals,
                    completedBookings
            );
        }
    }

    private int expireOverdueProposals(LocalDate today) {
        List<Proposal> overdue = proposalRepository.findByStatusAndValidUntilBefore(ProposalStatus.PENDING, today);
        if (overdue.isEmpty()) {
            return 0;
        }

        Map<Long, EventService> impactedServices = new LinkedHashMap<>();
        for (Proposal proposal : overdue) {
            proposal.setStatus(ProposalStatus.EXPIRED);
            proposalRepository.save(proposal);
            EventService serviceNeed = proposal.getQuoteRequest().getEventService();
            impactedServices.put(serviceNeed.getId(), serviceNeed);
        }

        for (EventService serviceNeed : impactedServices.values()) {
            quoteAndBookingService.refreshEventServiceStatus(serviceNeed);
        }
        return overdue.size();
    }

    private int completePastBookings(LocalDate today) {
        LocalDate cutoff = today.minusDays(1);
        List<Booking> pastConfirmed = bookingRepository.findByStatusAndEventDateBefore(BookingStatus.CONFIRMED, cutoff);
        if (pastConfirmed.isEmpty()) {
            return 0;
        }

        Instant now = Instant.now();
        for (Booking booking : pastConfirmed) {
            booking.setStatus(BookingStatus.COMPLETED);
            booking.setCompletedAt(now);
            bookingRepository.save(booking);

            historyRepository.save(BookingStatusHistory.builder()
                    .booking(booking)
                    .previousStatus(BookingStatus.CONFIRMED)
                    .newStatus(BookingStatus.COMPLETED)
                    .changedBy(booking.getOrganizer())
                    .reason("Clôture automatique après la date de l'événement")
                    .build());

            notificationService.notify(
                    booking.getOrganizer(),
                    "BOOKING_COMPLETED",
                    "Prestation terminée",
                    "Votre événement avec " + booking.getProfessional().getBusinessName()
                            + " est terminé. Partagez votre avis pour aider les prochains organisateurs.",
                    "EVENT",
                    booking.getEvent().getId()
            );
        }
        return pastConfirmed.size();
    }
}
