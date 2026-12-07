package ma.eventnear.dto.booking;

import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.entity.BookingStatusHistory;
import ma.eventnear.domain.enums.BookingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public record BookingResponse(
        Long id,
        Long proposalId,
        Long eventId,
        String eventTitle,
        Long eventServiceId,
        String categoryName,
        Long professionalId,
        String professionalName,
        String organizerName,
        BigDecimal agreedPrice,
        LocalDate eventDate,
        BookingStatus status,
        String cancellationReason,
        Instant confirmedAt,
        Instant completedAt,
        Instant cancelledAt,
        Instant createdAt,
        boolean reviewed,
        List<StatusHistoryItem> history
) {
    public record StatusHistoryItem(
            Long id,
            BookingStatus previousStatus,
            BookingStatus newStatus,
            String changedByName,
            String reason,
            Instant changedAt
    ) {
        public static StatusHistoryItem from(BookingStatusHistory h) {
            String actor = h.getChangedBy() != null
                    ? h.getChangedBy().getFirstName() + " " + h.getChangedBy().getLastName()
                    : "Système";
            return new StatusHistoryItem(
                    h.getId(),
                    h.getPreviousStatus(),
                    h.getNewStatus(),
                    actor,
                    h.getReason(),
                    h.getChangedAt()
            );
        }
    }

    public static BookingResponse from(Booking b, List<BookingStatusHistory> history, boolean reviewed) {
        List<StatusHistoryItem> historyItems = new ArrayList<>();
        for (BookingStatusHistory item : history) {
            historyItems.add(StatusHistoryItem.from(item));
        }

        return new BookingResponse(
                b.getId(),
                b.getProposal().getId(),
                b.getEvent().getId(),
                b.getEvent().getTitle(),
                b.getEventService().getId(),
                b.getEventService().getCategory().getName(),
                b.getProfessional().getId(),
                b.getProfessional().getBusinessName(),
                b.getOrganizer().getFirstName() + " " + b.getOrganizer().getLastName(),
                b.getAgreedPrice(),
                b.getEventDate(),
                b.getStatus(),
                b.getCancellationReason(),
                b.getConfirmedAt(),
                b.getCompletedAt(),
                b.getCancelledAt(),
                b.getCreatedAt(),
                reviewed,
                historyItems
        );
    }
}
