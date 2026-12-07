package ma.eventnear.dto.event;

import ma.eventnear.domain.entity.Event;
import ma.eventnear.domain.entity.EventService;
import ma.eventnear.domain.enums.EventServiceStatus;
import ma.eventnear.domain.enums.EventStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public record EventResponse(
        Long id,
        String title,
        Long eventTypeId,
        String eventTypeName,
        Long cityId,
        String cityName,
        LocalDate eventDate,
        Integer guestCount,
        BigDecimal totalBudget,
        String description,
        EventStatus status,
        Instant createdAt,
        List<EventServiceResponse> services
) {
    public record EventServiceResponse(
            Long id,
            Long categoryId,
            String categoryName,
            BigDecimal allocatedBudget,
            String notes,
            EventServiceStatus status
    ) {
        public static EventServiceResponse from(EventService es) {
            return new EventServiceResponse(
                    es.getId(),
                    es.getCategory().getId(),
                    es.getCategory().getName(),
                    es.getAllocatedBudget(),
                    es.getNotes(),
                    es.getStatus()
            );
        }
    }

    public static EventResponse from(Event event) {
        List<EventServiceResponse> serviceResponses = new ArrayList<>();
        for (EventService service : event.getServices()) {
            serviceResponses.add(EventServiceResponse.from(service));
        }

        return new EventResponse(
                event.getId(),
                event.getTitle(),
                event.getEventType().getId(),
                event.getEventType().getName(),
                event.getCity().getId(),
                event.getCity().getName(),
                event.getEventDate(),
                event.getGuestCount(),
                event.getTotalBudget(),
                event.getDescription(),
                event.getStatus(),
                event.getCreatedAt(),
                serviceResponses
        );
    }
}
