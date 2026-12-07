package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.Event;
import ma.eventnear.domain.entity.EventService;
import ma.eventnear.domain.entity.EventType;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.domain.enums.EventServiceStatus;
import ma.eventnear.dto.event.EventRequest;
import ma.eventnear.dto.event.EventResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.CategoryRepository;
import ma.eventnear.repository.CityRepository;
import ma.eventnear.repository.EventRepository;
import ma.eventnear.repository.EventTypeRepository;
import ma.eventnear.repository.QuoteRequestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ma.eventnear.service.ServiceSupport.trimOrNull;

@Service
@RequiredArgsConstructor
public class EventManagementService {

    private static final List<BookingStatus> ACTIVE_BOOKING_STATUSES = List.of(
            BookingStatus.PENDING_CONFIRMATION,
            BookingStatus.CONFIRMED,
            BookingStatus.COMPLETED
    );

    private final EventRepository eventRepository;
    private final ServiceSupport serviceSupport;
    private final CityRepository cityRepository;
    private final EventTypeRepository eventTypeRepository;
    private final CategoryRepository categoryRepository;
    private final BookingRepository bookingRepository;
    private final QuoteRequestRepository quoteRequestRepository;

    @Transactional(readOnly = true)
    public List<EventResponse> listMyEvents(String email) {
        User organizer = serviceSupport.requireUser(email);
        List<EventResponse> responses = new ArrayList<>();
        for (Event event : eventRepository.findByOrganizerIdOrderByEventDateAsc(organizer.getId())) {
            responses.add(EventResponse.from(event));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public EventResponse getMyEvent(String email, Long eventId) {
        return EventResponse.from(requireMyEvent(email, eventId));
    }

    @Transactional
    public EventResponse createEvent(String email, EventRequest request) {
        User organizer = serviceSupport.requireUser(email);
        EventType eventType = requireEventType(request.eventTypeId());
        City city = requireCity(request.cityId());

        Event event = Event.builder()
                .organizer(organizer)
                .eventType(eventType)
                .city(city)
                .title(request.title().trim())
                .eventDate(request.eventDate())
                .guestCount(request.guestCount())
                .totalBudget(request.totalBudget())
                .description(trimOrNull(request.description()))
                .build();

        addServices(event, request.services());
        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional
    public EventResponse updateEvent(String email, Long eventId, EventRequest request) {
        Event event = requireMyEvent(email, eventId);
        EventType eventType = requireEventType(request.eventTypeId());
        City city = requireCity(request.cityId());

        if (hasActiveBookings(event.getId()) && !event.getEventDate().equals(request.eventDate())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Impossible de modifier la date d'un événement ayant déjà une réservation en cours ou confirmée"
            );
        }

        event.setEventType(eventType);
        event.setCity(city);
        event.setTitle(request.title().trim());
        event.setEventDate(request.eventDate());
        event.setGuestCount(request.guestCount());
        event.setTotalBudget(request.totalBudget());
        event.setDescription(trimOrNull(request.description()));

        Set<Long> requestedCategoryIds = upsertRequestedServices(event, request.services());
        removeUnselectedServices(event, requestedCategoryIds);

        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional
    public void deleteEvent(String email, Long eventId) {
        Event event = requireMyEvent(email, eventId);
        if (!bookingRepository.findByEventIdOrderByCreatedAtDesc(event.getId()).isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Impossible de supprimer un événement rattaché à une réservation existante"
            );
        }
        eventRepository.delete(event);
    }

    private Event requireMyEvent(String email, Long eventId) {
        User organizer = serviceSupport.requireUser(email);
        return eventRepository.findByIdAndOrganizerId(eventId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));
    }

    private EventType requireEventType(Long eventTypeId) {
        return eventTypeRepository.findById(eventTypeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Type d'événement introuvable"));
    }

    private City requireCity(Long cityId) {
        return cityRepository.findById(cityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ville introuvable"));
    }

    private boolean hasActiveBookings(Long eventId) {
        for (Booking booking : bookingRepository.findByEventIdOrderByCreatedAtDesc(eventId)) {
            if (ACTIVE_BOOKING_STATUSES.contains(booking.getStatus())) {
                return true;
            }
        }
        return false;
    }

    private Set<Long> upsertRequestedServices(Event event, List<EventRequest.EventServiceInput> inputs) {
        Map<Long, EventService> existingByCategory = new HashMap<>();
        for (EventService existing : event.getServices()) {
            existingByCategory.put(existing.getCategory().getId(), existing);
        }

        Set<Long> requestedCategoryIds = new HashSet<>();
        for (EventRequest.EventServiceInput input : inputs) {
            if (!requestedCategoryIds.add(input.categoryId())) {
                continue;
            }
            EventService existing = existingByCategory.get(input.categoryId());
            if (existing != null) {
                if (input.allocatedBudget() != null) {
                    existing.setAllocatedBudget(input.allocatedBudget());
                }
                if (input.notes() != null) {
                    existing.setNotes(trimOrNull(input.notes()));
                }
            } else {
                event.getServices().add(buildEventService(event, input));
            }
        }
        return requestedCategoryIds;
    }

    private void removeUnselectedServices(Event event, Set<Long> requestedCategoryIds) {
        List<EventService> toRemove = new ArrayList<>();
        for (EventService existing : event.getServices()) {
            if (requestedCategoryIds.contains(existing.getCategory().getId())) {
                continue;
            }
            boolean hasBookings = !bookingRepository.findByEventServiceId(existing.getId()).isEmpty();
            boolean hasQuotes = !quoteRequestRepository.findByEventServiceId(existing.getId()).isEmpty();
            if (hasBookings || hasQuotes) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "Impossible de retirer la catégorie « " + existing.getCategory().getName()
                                + " » car des demandes de devis ou réservations y sont liées"
                );
            }
            toRemove.add(existing);
        }
        event.getServices().removeAll(toRemove);
    }

    private void addServices(Event event, List<EventRequest.EventServiceInput> inputs) {
        Set<Long> seenCategories = new HashSet<>();
        for (EventRequest.EventServiceInput input : inputs) {
            if (seenCategories.add(input.categoryId())) {
                event.getServices().add(buildEventService(event, input));
            }
        }
    }

    private EventService buildEventService(Event event, EventRequest.EventServiceInput input) {
        Category category = categoryRepository.findById(input.categoryId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Catégorie introuvable"));

        return EventService.builder()
                .event(event)
                .category(category)
                .allocatedBudget(input.allocatedBudget())
                .notes(trimOrNull(input.notes()))
                .status(EventServiceStatus.TO_SEARCH)
                .build();
    }
}
