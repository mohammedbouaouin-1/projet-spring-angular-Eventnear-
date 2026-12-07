package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.Event;
import ma.eventnear.domain.entity.EventService;
import ma.eventnear.domain.entity.EventType;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.EventServiceStatus;
import ma.eventnear.dto.event.EventRequest;
import ma.eventnear.dto.event.EventResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.CategoryRepository;
import ma.eventnear.repository.CityRepository;
import ma.eventnear.repository.EventRepository;
import ma.eventnear.repository.EventTypeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static ma.eventnear.service.ServiceSupport.trimOrNull;

@Service
@RequiredArgsConstructor
public class EventManagementService {

    private final EventRepository eventRepository;
    private final ServiceSupport serviceSupport;
    private final CityRepository cityRepository;
    private final EventTypeRepository eventTypeRepository;
    private final CategoryRepository categoryRepository;
    private final BookingRepository bookingRepository;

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

        Set<Long> addedCategories = new HashSet<>();
        for (EventRequest.EventServiceInput input : request.services()) {
            if (addedCategories.add(input.categoryId())) {
                event.getServices().add(buildEventService(event, input));
            }
        }

        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional
    public EventResponse updateEvent(String email, Long eventId, EventRequest request) {
        Event event = requireMyEvent(email, eventId);
        event.setEventType(requireEventType(request.eventTypeId()));
        event.setCity(requireCity(request.cityId()));
        event.setTitle(request.title().trim());
        event.setEventDate(request.eventDate());
        event.setGuestCount(request.guestCount());
        event.setTotalBudget(request.totalBudget());
        event.setDescription(trimOrNull(request.description()));

        syncServices(event, request.services());
        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional
    public void deleteEvent(String email, Long eventId) {
        Event event = requireMyEvent(email, eventId);
        if (!bookingRepository.findByEventIdOrderByCreatedAtDesc(event.getId()).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Impossible de supprimer un événement qui a déjà une réservation");
        }
        eventRepository.delete(event);
    }

    private void syncServices(Event event, List<EventRequest.EventServiceInput> inputs) {
        Set<Long> requestedIds = new HashSet<>();
        for (EventRequest.EventServiceInput input : inputs) {
            if (!requestedIds.add(input.categoryId())) {
                continue;
            }
            EventService existing = findServiceByCategory(event, input.categoryId());
            if (existing != null) {
                existing.setAllocatedBudget(input.allocatedBudget());
                existing.setNotes(trimOrNull(input.notes()));
            } else {
                event.getServices().add(buildEventService(event, input));
            }
        }

        List<EventService> toRemove = new ArrayList<>();
        for (EventService existing : event.getServices()) {
            if (!requestedIds.contains(existing.getCategory().getId())) {
                if (!bookingRepository.findByEventServiceId(existing.getId()).isEmpty()) {
                    throw new ApiException(HttpStatus.CONFLICT, "Impossible de retirer une catégorie déjà réservée");
                }
                toRemove.add(existing);
            }
        }
        event.getServices().removeAll(toRemove);
    }

    private EventService findServiceByCategory(Event event, Long categoryId) {
        for (EventService service : event.getServices()) {
            if (service.getCategory().getId().equals(categoryId)) {
                return service;
            }
        }
        return null;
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
}
