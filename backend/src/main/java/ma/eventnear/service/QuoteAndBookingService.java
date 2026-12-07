package ma.eventnear.service;

import lombok.RequiredArgsConstructor;
import ma.eventnear.domain.entity.Availability;
import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.entity.BookingStatusHistory;
import ma.eventnear.domain.entity.Event;
import ma.eventnear.domain.entity.EventService;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.entity.Proposal;
import ma.eventnear.domain.entity.QuoteRequest;
import ma.eventnear.domain.entity.ServiceOffering;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.AvailabilityStatus;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.domain.enums.EventServiceStatus;
import ma.eventnear.domain.enums.ProposalStatus;
import ma.eventnear.domain.enums.QuoteRequestStatus;
import ma.eventnear.domain.enums.VerificationStatus;
import ma.eventnear.dto.booking.BookingResponse;
import ma.eventnear.dto.quote.ProposalCreate;
import ma.eventnear.dto.quote.ProposalResponse;
import ma.eventnear.dto.quote.QuoteRequestCreate;
import ma.eventnear.dto.quote.QuoteRequestResponse;
import ma.eventnear.exception.ApiException;
import ma.eventnear.exception.ProposalExpiredException;
import ma.eventnear.repository.AvailabilityRepository;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.BookingStatusHistoryRepository;
import ma.eventnear.repository.EventRepository;
import ma.eventnear.repository.EventServiceRepository;
import ma.eventnear.repository.ProfessionalProfileRepository;
import ma.eventnear.repository.ProposalRepository;
import ma.eventnear.repository.QuoteRequestRepository;
import ma.eventnear.repository.ReviewRepository;
import ma.eventnear.repository.ServiceOfferingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static ma.eventnear.service.ServiceSupport.trimOrNull;

@Service
@RequiredArgsConstructor
public class QuoteAndBookingService {

    private static final List<BookingStatus> FINAL_BOOKING_STATUSES = List.of(
            BookingStatus.CONFIRMED,
            BookingStatus.COMPLETED
    );

    private final ServiceSupport serviceSupport;
    private final EventRepository eventRepository;
    private final EventServiceRepository eventServiceRepository;
    private final ProfessionalProfileRepository profileRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final QuoteRequestRepository quoteRequestRepository;
    private final ProposalRepository proposalRepository;
    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository historyRepository;
    private final AvailabilityRepository availabilityRepository;
    private final ReviewRepository reviewRepository;
    private final NotificationService notificationService;

    @Transactional
    public QuoteRequestResponse createQuoteRequest(String organizerEmail, Long eventId, QuoteRequestCreate request) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        Event event = eventRepository.findByIdAndOrganizerId(eventId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Événement introuvable"));

        EventService eventService = eventServiceRepository.findByIdAndEventId(request.eventServiceId(), event.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Besoin de service introuvable pour cet événement"));

        if (bookingRepository.existsByEventServiceIdAndStatusIn(eventService.getId(), FINAL_BOOKING_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "Un prestataire est déjà confirmé pour ce besoin");
        }

        ProfessionalProfile pro = requireActiveProfessional(request.professionalId());

        if (hasOngoingExchange(eventService.getId(), pro.getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Une demande ou proposition est déjà en cours auprès de ce prestataire pour ce besoin"
            );
        }

        ServiceOffering serviceOffering = resolveRequestedService(request.serviceId(), pro.getId(), eventService);

        QuoteRequest quoteRequest = quoteRequestRepository.save(QuoteRequest.builder()
                .event(event)
                .eventService(eventService)
                .organizer(organizer)
                .professional(pro)
                .service(serviceOffering)
                .requestedDate(event.getEventDate())
                .guestCount(event.getGuestCount())
                .budgetHint(request.budgetHint() != null ? request.budgetHint() : eventService.getAllocatedBudget())
                .message(trimOrNull(request.message()))
                .status(QuoteRequestStatus.SENT)
                .build());

        refreshEventServiceStatus(eventService);

        notificationService.notify(
                pro.getUser(),
                "QUOTE_REQUEST_RECEIVED",
                "Nouvelle demande de devis",
                organizer.getFirstName() + " demande un devis pour « " + event.getTitle() + " » (" + eventService.getCategory().getName() + ").",
                "QUOTE_REQUEST",
                quoteRequest.getId()
        );

        return QuoteRequestResponse.from(quoteRequest);
    }

    @Transactional(readOnly = true)
    public List<QuoteRequestResponse> listProQuoteRequests(String proEmail) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        List<QuoteRequestResponse> responses = new ArrayList<>();
        for (QuoteRequest request : quoteRequestRepository.findByProfessionalIdOrderByCreatedAtDesc(pro.getId())) {
            responses.add(QuoteRequestResponse.from(request));
        }
        return responses;
    }

    @Transactional
    public QuoteRequestResponse declineQuoteRequest(String proEmail, Long quoteRequestId) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        QuoteRequest quoteRequest = quoteRequestRepository.findByIdAndProfessionalId(quoteRequestId, pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Demande de devis introuvable"));

        if (quoteRequest.getStatus() != QuoteRequestStatus.SENT) {
            throw new ApiException(HttpStatus.CONFLICT, "Seule une demande en attente peut être refusée");
        }

        quoteRequest.setStatus(QuoteRequestStatus.DECLINED);
        quoteRequestRepository.save(quoteRequest);
        refreshEventServiceStatus(quoteRequest.getEventService());

        notificationService.notify(
                quoteRequest.getOrganizer(),
                "QUOTE_REQUEST_DECLINED",
                "Demande de devis refusée",
                pro.getBusinessName() + " a décliné votre demande pour « " + quoteRequest.getEvent().getTitle() + " ».",
                "EVENT",
                quoteRequest.getEvent().getId()
        );

        return QuoteRequestResponse.from(quoteRequest);
    }

    @Transactional
    public ProposalResponse submitProposal(String proEmail, Long quoteRequestId, ProposalCreate request) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        QuoteRequest quoteRequest = quoteRequestRepository.findByIdAndProfessionalId(quoteRequestId, pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Demande de devis introuvable"));

        if (quoteRequest.getStatus() != QuoteRequestStatus.SENT) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette demande ne peut plus recevoir de proposition");
        }
        if (proposalRepository.findByQuoteRequestId(quoteRequest.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Une proposition existe déjà pour cette demande");
        }

        Proposal proposal = proposalRepository.save(Proposal.builder()
                .quoteRequest(quoteRequest)
                .professional(pro)
                .proposedPrice(request.proposedPrice())
                .includedServices(request.includedServices().trim())
                .conditions(trimOrNull(request.conditions()))
                .message(trimOrNull(request.message()))
                .validUntil(request.validUntil())
                .status(ProposalStatus.PENDING)
                .build());

        quoteRequest.setStatus(QuoteRequestStatus.QUOTED);
        quoteRequestRepository.save(quoteRequest);
        refreshEventServiceStatus(quoteRequest.getEventService());

        notificationService.notify(
                quoteRequest.getOrganizer(),
                "PROPOSAL_RECEIVED",
                "Nouvelle proposition reçue",
                pro.getBusinessName() + " vous a envoyé un devis de " + request.proposedPrice() + " DH pour « " + quoteRequest.getEvent().getTitle() + " ».",
                "EVENT",
                quoteRequest.getEvent().getId()
        );

        return ProposalResponse.from(proposal);
    }

    @Transactional(readOnly = true)
    public List<ProposalResponse> listProProposals(String proEmail) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        List<ProposalResponse> responses = new ArrayList<>();
        for (Proposal proposal : proposalRepository.findByProfessionalIdOrderByCreatedAtDesc(pro.getId())) {
            responses.add(ProposalResponse.from(proposal));
        }
        return responses;
    }

    @Transactional
    public ProposalResponse withdrawProposal(String proEmail, Long proposalId) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        Proposal proposal = proposalRepository.findByIdAndProfessionalId(proposalId, pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Proposition introuvable"));

        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Impossible de retirer une proposition déjà traitée");
        }

        proposal.setStatus(ProposalStatus.WITHDRAWN);
        proposalRepository.save(proposal);
        refreshEventServiceStatus(proposal.getQuoteRequest().getEventService());
        return ProposalResponse.from(proposal);
    }

    // noRollbackFor conserve le statut EXPIRED en base même lorsque l'exception est levée
    @Transactional(noRollbackFor = ProposalExpiredException.class)
    public BookingResponse acceptProposal(String organizerEmail, Long proposalId) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        Proposal proposal = proposalRepository.findByIdAndQuoteRequestOrganizerId(proposalId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Proposition introuvable"));

        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette proposition n'est plus en attente");
        }

        if (proposal.getValidUntil().isBefore(LocalDate.now())) {
            proposal.setStatus(ProposalStatus.EXPIRED);
            proposalRepository.save(proposal);
            refreshEventServiceStatus(proposal.getQuoteRequest().getEventService());
            throw new ProposalExpiredException("Cette proposition a expiré");
        }

        EventService eventService = proposal.getQuoteRequest().getEventService();
        if (bookingRepository.existsByEventServiceIdAndStatusIn(eventService.getId(), FINAL_BOOKING_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "Une réservation est déjà confirmée pour ce besoin");
        }

        proposal.setStatus(ProposalStatus.ACCEPTED);
        proposalRepository.save(proposal);

        QuoteRequest quoteRequest = proposal.getQuoteRequest();
        Booking booking = bookingRepository.save(Booking.builder()
                .proposal(proposal)
                .event(quoteRequest.getEvent())
                .eventService(eventService)
                .organizer(organizer)
                .professional(proposal.getProfessional())
                .service(quoteRequest.getService())
                .agreedPrice(proposal.getProposedPrice())
                .eventDate(quoteRequest.getEvent().getEventDate())
                .status(BookingStatus.PENDING_CONFIRMATION)
                .build());

        recordHistory(booking, null, BookingStatus.PENDING_CONFIRMATION, organizer, "Proposition acceptée par l'organisateur");
        refreshEventServiceStatus(eventService);

        notificationService.notify(
                proposal.getProfessional().getUser(),
                "PROPOSAL_ACCEPTED",
                "Devis accepté - confirmation requise",
                organizer.getFirstName() + " a accepté votre proposition de " + proposal.getProposedPrice() + " DH. Veuillez confirmer votre disponibilité.",
                "BOOKING",
                booking.getId()
        );

        return toBookingResponse(booking);
    }

    @Transactional
    public ProposalResponse rejectProposal(String organizerEmail, Long proposalId) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        Proposal proposal = proposalRepository.findByIdAndQuoteRequestOrganizerId(proposalId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Proposition introuvable"));

        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette proposition ne peut plus être refusée");
        }

        proposal.setStatus(ProposalStatus.REJECTED);
        proposalRepository.save(proposal);
        refreshEventServiceStatus(proposal.getQuoteRequest().getEventService());

        notificationService.notify(
                proposal.getProfessional().getUser(),
                "PROPOSAL_REJECTED",
                "Proposition non retenue",
                "Votre proposition pour « " + proposal.getQuoteRequest().getEvent().getTitle() + " » n'a pas été retenue.",
                "PROPOSAL",
                proposal.getId()
        );

        return ProposalResponse.from(proposal);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> listProBookings(String proEmail) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        List<BookingResponse> responses = new ArrayList<>();
        for (Booking booking : bookingRepository.findByProfessionalIdOrderByEventDateAsc(pro.getId())) {
            responses.add(toBookingResponse(booking));
        }
        return responses;
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> listOrganizerBookings(String organizerEmail) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        List<BookingResponse> responses = new ArrayList<>();
        for (Booking booking : bookingRepository.findByOrganizerIdOrderByEventDateAsc(organizer.getId())) {
            responses.add(toBookingResponse(booking));
        }
        return responses;
    }

    @Transactional
    public BookingResponse confirmBooking(String proEmail, Long bookingId) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        // Verrou pessimiste sur le profil pour empêcher deux confirmations simultanées à la même date
        profileRepository.findByIdForUpdate(pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profil prestataire introuvable"));

        Booking booking = bookingRepository.findByIdAndProfessionalId(bookingId, pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Réservation introuvable"));

        if (booking.getStatus() != BookingStatus.PENDING_CONFIRMATION) {
            throw new ApiException(HttpStatus.CONFLICT, "Seule une réservation en attente peut être confirmée");
        }
        if (bookingRepository.existsByEventServiceIdAndStatusIn(booking.getEventService().getId(), FINAL_BOOKING_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ce besoin dispose déjà d'une réservation confirmée");
        }

        boolean dateAlreadyBooked = bookingRepository.existsByProfessionalIdAndEventDateAndStatusIn(
                pro.getId(), booking.getEventDate(), FINAL_BOOKING_STATUSES);
        boolean dateUnavailable = availabilityRepository.existsByProfessionalIdAndUnavailableDate(
                pro.getId(), booking.getEventDate());
        if (dateAlreadyBooked || dateUnavailable) {
            throw new ApiException(HttpStatus.CONFLICT, "Conflit de disponibilité : vous êtes déjà indisponible à cette date");
        }

        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setConfirmedAt(Instant.now());
        bookingRepository.save(booking);

        availabilityRepository.save(Availability.builder()
                .professional(pro)
                .unavailableDate(booking.getEventDate())
                .status(AvailabilityStatus.BOOKED)
                .bookingId(booking.getId())
                .note("Réservation confirmée - " + booking.getEvent().getTitle())
                .build());

        rejectCompetingProposals(booking);
        cancelCompetingPendingBookings(booking, pro.getUser());

        recordHistory(booking, BookingStatus.PENDING_CONFIRMATION, BookingStatus.CONFIRMED, pro.getUser(), "Disponibilité confirmée par le prestataire");
        refreshEventServiceStatus(booking.getEventService());

        notificationService.notify(
                booking.getOrganizer(),
                "BOOKING_CONFIRMED",
                "Réservation confirmée",
                pro.getBusinessName() + " a confirmé sa disponibilité pour le " + booking.getEventDate() + ".",
                "EVENT",
                booking.getEvent().getId()
        );

        return toBookingResponse(booking);
    }

    @Transactional
    public BookingResponse cancelBookingAsPro(String proEmail, Long bookingId, String reason) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        Booking booking = bookingRepository.findByIdAndProfessionalId(bookingId, pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Réservation introuvable"));
        return cancelBookingInternal(booking, pro.getUser(), booking.getOrganizer(), reason);
    }

    @Transactional
    public BookingResponse cancelBookingAsOrganizer(String organizerEmail, Long bookingId, String reason) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        Booking booking = bookingRepository.findByIdAndOrganizerId(bookingId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Réservation introuvable"));
        return cancelBookingInternal(booking, organizer, booking.getProfessional().getUser(), reason);
    }

    @Transactional
    public BookingResponse completeBookingAsPro(String proEmail, Long bookingId) {
        ProfessionalProfile pro = requireProProfile(proEmail);
        Booking booking = bookingRepository.findByIdAndProfessionalId(bookingId, pro.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Réservation introuvable"));
        return completeBookingInternal(booking, pro.getUser(), booking.getOrganizer());
    }

    @Transactional
    public BookingResponse completeBookingAsOrganizer(String organizerEmail, Long bookingId) {
        User organizer = serviceSupport.requireUser(organizerEmail);
        Booking booking = bookingRepository.findByIdAndOrganizerId(bookingId, organizer.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Réservation introuvable"));
        return completeBookingInternal(booking, organizer, booking.getProfessional().getUser());
    }

    public BookingResponse toBookingResponse(Booking booking) {
        List<BookingStatusHistory> history = historyRepository.findByBookingIdOrderByChangedAtDesc(booking.getId());
        boolean reviewed = reviewRepository.existsByBookingId(booking.getId());
        return BookingResponse.from(booking, history, reviewed);
    }

    void refreshEventServiceStatus(EventService eventService) {
        eventService.setStatus(computeEventServiceStatus(eventService.getId()));
        eventServiceRepository.save(eventService);
    }

    private EventServiceStatus computeEventServiceStatus(Long eventServiceId) {
        List<Booking> bookings = bookingRepository.findByEventServiceId(eventServiceId);
        boolean hasPendingBooking = false;
        for (Booking booking : bookings) {
            if (booking.getStatus() == BookingStatus.CONFIRMED || booking.getStatus() == BookingStatus.COMPLETED) {
                return EventServiceStatus.CONFIRMED;
            }
            if (booking.getStatus() == BookingStatus.PENDING_CONFIRMATION) {
                hasPendingBooking = true;
            }
        }
        if (hasPendingBooking) {
            return EventServiceStatus.PENDING_CONFIRMATION;
        }

        for (Proposal proposal : proposalRepository.findByQuoteRequestEventServiceId(eventServiceId)) {
            if (proposal.getStatus() == ProposalStatus.PENDING) {
                return EventServiceStatus.PROPOSAL_RECEIVED;
            }
        }

        for (QuoteRequest request : quoteRequestRepository.findByEventServiceId(eventServiceId)) {
            if (request.getStatus() == QuoteRequestStatus.SENT) {
                return EventServiceStatus.QUOTE_REQUESTED;
            }
        }
        return EventServiceStatus.TO_SEARCH;
    }

    private ProfessionalProfile requireActiveProfessional(Long professionalId) {
        ProfessionalProfile pro = profileRepository.findById(professionalId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Prestataire introuvable"));
        if (!Boolean.TRUE.equals(pro.getUser().getActive()) || pro.getVerificationStatus() == VerificationStatus.REJECTED) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Prestataire introuvable");
        }
        return pro;
    }

    private boolean hasOngoingExchange(Long eventServiceId, Long professionalId) {
        if (quoteRequestRepository.existsByEventServiceIdAndProfessionalIdAndStatusIn(
                eventServiceId, professionalId, List.of(QuoteRequestStatus.SENT))) {
            return true;
        }
        for (Proposal proposal : proposalRepository.findByQuoteRequestEventServiceIdAndStatus(eventServiceId, ProposalStatus.PENDING)) {
            if (proposal.getProfessional().getId().equals(professionalId)) {
                return true;
            }
        }
        for (Booking booking : bookingRepository.findByEventServiceId(eventServiceId)) {
            if (booking.getProfessional().getId().equals(professionalId) && booking.getStatus() != BookingStatus.CANCELLED) {
                return true;
            }
        }
        return false;
    }

    private ServiceOffering resolveRequestedService(Long serviceId, Long professionalId, EventService eventService) {
        if (serviceId == null) {
            return null;
        }
        ServiceOffering offering = serviceOfferingRepository.findByIdAndProfessionalId(serviceId, professionalId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Prestation introuvable chez ce prestataire"));
        if (!Boolean.TRUE.equals(offering.getActive())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Prestation introuvable chez ce prestataire");
        }
        if (!offering.getCategory().getId().equals(eventService.getCategory().getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "La prestation choisie ne correspond pas à la catégorie du besoin sélectionné");
        }
        return offering;
    }

    private void rejectCompetingProposals(Booking confirmedBooking) {
        List<Proposal> competingProposals = proposalRepository.findByQuoteRequestEventServiceIdAndStatus(
                confirmedBooking.getEventService().getId(), ProposalStatus.PENDING);
        for (Proposal competing : competingProposals) {
            competing.setStatus(ProposalStatus.REJECTED);
            proposalRepository.save(competing);
            notificationService.notify(
                    competing.getProfessional().getUser(),
                    "PROPOSAL_CLOSED",
                    "Besoin pourvu",
                    "L'organisateur a confirmé un autre prestataire pour « " + confirmedBooking.getEvent().getTitle() + " ».",
                    "PROPOSAL",
                    competing.getId()
            );
        }
    }

    private void cancelCompetingPendingBookings(Booking confirmedBooking, User actor) {
        List<Booking> competingBookings = bookingRepository.findByEventServiceId(confirmedBooking.getEventService().getId());
        for (Booking other : competingBookings) {
            if (other.getId().equals(confirmedBooking.getId()) || other.getStatus() != BookingStatus.PENDING_CONFIRMATION) {
                continue;
            }
            String reason = "Un autre prestataire a été confirmé pour ce besoin";
            other.setStatus(BookingStatus.CANCELLED);
            other.setCancellationReason(reason);
            bookingRepository.save(other);
            recordHistory(other, BookingStatus.PENDING_CONFIRMATION, BookingStatus.CANCELLED, actor, reason);
            notificationService.notify(
                    other.getProfessional().getUser(),
                    "BOOKING_CLOSED",
                    "Besoin pourvu",
                    "L'organisateur a confirmé un autre prestataire pour « " + confirmedBooking.getEvent().getTitle() + " ».",
                    "BOOKING",
                    other.getId()
            );
        }
    }

    private BookingResponse cancelBookingInternal(Booking booking, User actor, User notifyTarget, String reason) {
        if (booking.getStatus() != BookingStatus.PENDING_CONFIRMATION && booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette réservation ne peut plus être annulée");
        }

        BookingStatus previous = booking.getStatus();
        if (previous == BookingStatus.CONFIRMED) {
            Optional<Availability> bookedSlot = availabilityRepository.findByBookingId(booking.getId());
            if (bookedSlot.isPresent()) {
                availabilityRepository.delete(bookedSlot.get());
            }
        }

        String trimmedReason = reason.trim();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(trimmedReason);
        booking.setCancelledAt(Instant.now());
        bookingRepository.save(booking);

        recordHistory(booking, previous, BookingStatus.CANCELLED, actor, trimmedReason);
        refreshEventServiceStatus(booking.getEventService());

        notificationService.notify(
                notifyTarget,
                "BOOKING_CANCELLED",
                "Réservation annulée",
                "La réservation pour « " + booking.getEvent().getTitle() + " » a été annulée (" + trimmedReason + ").",
                "BOOKING",
                booking.getId()
        );

        return toBookingResponse(booking);
    }

    private BookingResponse completeBookingInternal(Booking booking, User actor, User notifyTarget) {
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "Seule une réservation confirmée peut être clôturée");
        }
        if (booking.getEventDate().isAfter(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Une prestation ne peut être clôturée qu'à partir de la date de l'événement");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        booking.setCompletedAt(Instant.now());
        bookingRepository.save(booking);

        recordHistory(booking, BookingStatus.CONFIRMED, BookingStatus.COMPLETED, actor, "Prestation terminée");

        notificationService.notify(
                notifyTarget,
                "BOOKING_COMPLETED",
                "Prestation terminée",
                "La réservation pour « " + booking.getEvent().getTitle() + " » est marquée comme terminée.",
                "BOOKING",
                booking.getId()
        );

        return toBookingResponse(booking);
    }

    private void recordHistory(Booking booking, BookingStatus prev, BookingStatus next, User actor, String reason) {
        historyRepository.save(BookingStatusHistory.builder()
                .booking(booking)
                .previousStatus(prev)
                .newStatus(next)
                .changedBy(actor)
                .reason(reason)
                .build());
    }

    private ProfessionalProfile requireProProfile(String email) {
        return profileRepository.findByUserEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profil professionnel introuvable"));
    }
}
