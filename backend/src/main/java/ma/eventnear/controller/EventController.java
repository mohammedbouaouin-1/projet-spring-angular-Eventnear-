package ma.eventnear.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.eventnear.dto.event.EventRequest;
import ma.eventnear.dto.event.EventResponse;
import ma.eventnear.service.EventManagementService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
public class EventController {

    private final EventManagementService eventService;

    @GetMapping
    public List<EventResponse> listMyEvents(Authentication auth) {
        return eventService.listMyEvents(auth.getName());
    }

    @GetMapping("/{eventId}")
    public EventResponse getMyEvent(Authentication auth, @PathVariable Long eventId) {
        return eventService.getMyEvent(auth.getName(), eventId);
    }

    @PostMapping
    public ResponseEntity<EventResponse> createEvent(
            Authentication auth,
            @Valid @RequestBody EventRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(eventService.createEvent(auth.getName(), request));
    }

    @PutMapping("/{eventId}")
    public EventResponse updateEvent(
            Authentication auth,
            @PathVariable Long eventId,
            @Valid @RequestBody EventRequest request
    ) {
        return eventService.updateEvent(auth.getName(), eventId, request);
    }

    @DeleteMapping("/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEvent(Authentication auth, @PathVariable Long eventId) {
        eventService.deleteEvent(auth.getName(), eventId);
    }
}
