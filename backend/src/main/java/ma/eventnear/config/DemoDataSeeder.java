package ma.eventnear.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.eventnear.domain.entity.Availability;
import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.entity.BookingStatusHistory;
import ma.eventnear.domain.entity.Category;
import ma.eventnear.domain.entity.City;
import ma.eventnear.domain.entity.Event;
import ma.eventnear.domain.entity.EventService;
import ma.eventnear.domain.entity.EventType;
import ma.eventnear.domain.entity.Favorite;
import ma.eventnear.domain.entity.ProfessionalArea;
import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.entity.Proposal;
import ma.eventnear.domain.entity.QuoteRequest;
import ma.eventnear.domain.entity.Review;
import ma.eventnear.domain.entity.ServiceImage;
import ma.eventnear.domain.entity.ServiceOffering;
import ma.eventnear.domain.entity.User;
import ma.eventnear.domain.enums.AvailabilityStatus;
import ma.eventnear.domain.enums.BookingStatus;
import ma.eventnear.domain.enums.EventServiceStatus;
import ma.eventnear.domain.enums.EventStatus;
import ma.eventnear.domain.enums.ModerationStatus;
import ma.eventnear.domain.enums.PriceType;
import ma.eventnear.domain.enums.ProposalStatus;
import ma.eventnear.domain.enums.QuoteRequestStatus;
import ma.eventnear.domain.enums.UserRole;
import ma.eventnear.domain.enums.VerificationStatus;
import ma.eventnear.repository.AvailabilityRepository;
import ma.eventnear.repository.BookingRepository;
import ma.eventnear.repository.BookingStatusHistoryRepository;
import ma.eventnear.repository.CategoryRepository;
import ma.eventnear.repository.CityRepository;
import ma.eventnear.repository.EventRepository;
import ma.eventnear.repository.EventServiceRepository;
import ma.eventnear.repository.EventTypeRepository;
import ma.eventnear.repository.FavoriteRepository;
import ma.eventnear.repository.ProfessionalProfileRepository;
import ma.eventnear.repository.ProposalRepository;
import ma.eventnear.repository.QuoteRequestRepository;
import ma.eventnear.repository.ReviewRepository;
import ma.eventnear.repository.ServiceOfferingRepository;
import ma.eventnear.repository.UserRepository;
import ma.eventnear.service.NotificationService;
import ma.eventnear.service.ReviewService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class DemoDataSeeder implements CommandLineRunner {

    private static final String DEMO_PASSWORD = "Demo1234!";
    private static final Map<String, List<String>> DEMO_IMAGES_BY_CATEGORY = Map.of(
            "salle", List.of("/images/salle.jpg", "/images/hero-fes.jpg", "/images/decoration.jpg"),
            "traiteur", List.of("/images/traiteur.jpg", "/images/patisserie.jpg", "/images/hero-fes.jpg"),
            "dj-animation", List.of("/images/dj-animation.jpg", "/images/audiovisuel.jpg", "/images/hero-fes.jpg"),
            "photo-video", List.of("/images/photo-video.jpg", "/images/hero-fes.jpg", "/images/salle.jpg"),
            "decoration", List.of("/images/decoration.jpg", "/images/salle.jpg", "/images/hero-fes.jpg")
    );

    private final UserRepository userRepository;
    private final CityRepository cityRepository;
    private final CategoryRepository categoryRepository;
    private final EventTypeRepository eventTypeRepository;
    private final ProfessionalProfileRepository profileRepository;
    private final ServiceOfferingRepository serviceRepository;
    private final EventRepository eventRepository;
    private final EventServiceRepository eventServiceRepository;
    private final QuoteRequestRepository quoteRequestRepository;
    private final ProposalRepository proposalRepository;
    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository historyRepository;
    private final AvailabilityRepository availabilityRepository;
    private final ReviewRepository reviewRepository;
    private final FavoriteRepository favoriteRepository;
    private final ReviewService reviewService;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed.demo-enabled:true}")
    private boolean demoEnabled;

    @Override
    @Transactional
    public void run(String... args) {
        if (!demoEnabled) {
            return;
        }

        Map<String, City> cities = loadCitiesByName();
        Map<String, Category> categories = loadCategoriesBySlug();
        Map<String, EventType> eventTypes = loadEventTypesBySlug();

        City fes = cities.get("Fès");
        if (fes == null || categories.isEmpty()) {
            return;
        }

        if (profileRepository.count() == 0) {
            seedInitialProviders(fes, cities, categories);
            seedDemoOrganizerAndWedding(fes, categories, eventTypes);
            log.info("Données de démonstration pour Fès initialisées (5 prestataires + 1 organisateur démo).");
        }

        attachMissingDemoImages();
        seedSecondaryOffers(categories);
        seedDemoAvailabilities();
        seedDemoReviews(fes, eventTypes);
        syncRatingsFromRealReviews();
        seedActiveDemoJourney();
    }

    private void seedInitialProviders(City fes, Map<String, City> cities, Map<String, Category> categories) {
        City meknes = cities.get("Meknès");
        City ifrane = cities.get("Ifrane");

        List<DemoProvider> providers = List.of(
                new DemoProvider(
                        "palais.zellige@demo.eventnear.ma", "Karim", "Tazi", "0661102030",
                        "Palais Zellige Fès",
                        "Salle de réception traditionnelle et moderne pouvant accueillir jusqu'à 350 invités au cœur de Fès.",
                        fes, "Route d'Imouzzer, Fès", "@palaiszellige",
                        listExistingCities(meknes),
                        categories.get("salle"), "Location Salle Complète (Soirée)",
                        "Salle climatisée, parking privé, loge mariés et sonorisation de base.",
                        PriceType.FIXED, new BigDecimal("12000"), null, VerificationStatus.VERIFIED
                ),
                new DemoProvider(
                        "dar.elkaram@demo.eventnear.ma", "Fatima", "Fassi", "0662203040",
                        "Traiteur Dar El Karam",
                        "Gastronomie marocaine authentique pour mariages, fiançailles et séminaires d'entreprise.",
                        fes, "Ville Nouvelle, Fès", "@traiteurdarelkaram",
                        listExistingCities(meknes, ifrane),
                        categories.get("traiteur"), "Menu Mariage Royal (par invité)",
                        "Entrées variées, pastilla, méchoui, fruits de saison, thé et pâtisseries marocaines avec service complet.",
                        PriceType.PER_GUEST, new BigDecimal("180"), new BigDecimal("260"), VerificationStatus.VERIFIED
                ),
                new DemoProvider(
                        "dj.atlas@demo.eventnear.ma", "Mehdi", "Alaoui", "0663304050",
                        "DJ Atlas Fès",
                        "Animation musicale généraliste, chaabi, orientale et internationale avec éclairage scénique.",
                        fes, "Champs de Course, Fès", "@djatlasfes",
                        listExistingCities(meknes),
                        categories.get("dj-animation"), "Pack Soirée DJ + Lumière",
                        "Installation complète, DJ jusqu'à 4h, jeux de lumières et micros sans fil.",
                        PriceType.FIXED, new BigDecimal("3000"), null, VerificationStatus.VERIFIED
                ),
                new DemoProvider(
                        "studio.lumiere@demo.eventnear.ma", "Yasmine", "Berrada", "0664405060",
                        "Studio Lumière Médina",
                        "Reportage photo et film 4K pour mariages, graduations et conférences.",
                        fes, "Avenue Hassan II, Fès", "@studiolumierefes",
                        listExistingCities(ifrane),
                        categories.get("photo-video"), "Couverture Photo & Vidéo Journée",
                        "2 opérateurs, 300 photos retouchées, film monté 4K et galerie privée.",
                        PriceType.STARTING_FROM, new BigDecimal("3500"), new BigDecimal("6000"), VerificationStatus.VERIFIED
                ),
                new DemoProvider(
                        "fes.decor@demo.eventnear.ma", "Sanae", "Chraibi", "0665506070",
                        "Fès Décor & Fleurs",
                        "Scénographie florale, tables d'honneur, arches et éclairage d'ambiance sur mesure.",
                        fes, "Quartier Atlas, Fès", "@fesdecorfleurs",
                        List.of(),
                        categories.get("decoration"), "Décoration Salle & Tables d'honneur",
                        "Compositions florales fraîches, chemins de table, éclairage tamisé et coin photo.",
                        PriceType.INDICATIVE, new BigDecimal("4500"), new BigDecimal("8000"), VerificationStatus.PENDING
                )
        );

        for (DemoProvider provider : providers) {
            seedProvider(provider);
        }
    }

    private void seedProvider(DemoProvider data) {
        if (data.category() == null || userRepository.existsByEmailIgnoreCase(data.email())) {
            return;
        }

        User user = userRepository.save(User.builder()
                .email(data.email())
                .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                .firstName(data.firstName())
                .lastName(data.lastName())
                .phone(data.phone())
                .role(UserRole.PROFESSIONAL)
                .active(true)
                .build());

        ProfessionalProfile profile = ProfessionalProfile.builder()
                .user(user)
                .businessName(data.businessName())
                .description(data.description())
                .primaryCity(data.primaryCity())
                .address(data.address())
                .instagramHandle(data.instagram())
                .verificationStatus(data.verificationStatus())
                .verifiedAt(data.verificationStatus() == VerificationStatus.VERIFIED ? Instant.now() : null)
                .averageRating(BigDecimal.ZERO)
                .reviewCount(0)
                .isDemo(true)
                .build();

        for (City city : data.extraAreas()) {
            profile.getAreas().add(ProfessionalArea.builder()
                    .professional(profile)
                    .city(city)
                    .travelFee(new BigDecimal("400"))
                    .build());
        }

        ProfessionalProfile savedProfile = profileRepository.save(profile);

        ServiceOffering offering = ServiceOffering.builder()
                .professional(savedProfile)
                .category(data.category())
                .title(data.serviceTitle())
                .description(data.serviceDescription())
                .priceType(data.priceType())
                .minPrice(data.minPrice())
                .maxPrice(data.maxPrice())
                .priceUpdatedAt(Instant.now())
                .active(true)
                .isDemo(true)
                .build();

        List<String> imageUrls = DEMO_IMAGES_BY_CATEGORY.getOrDefault(data.category().getSlug(), List.of());
        addImagesIfMissing(offering, imageUrls);
        serviceRepository.save(offering);
    }

    private void seedDemoOrganizerAndWedding(City fes, Map<String, Category> categories, Map<String, EventType> eventTypes) {
        if (userRepository.existsByEmailIgnoreCase("organisateur.demo@eventnear.ma")) {
            return;
        }

        User demoOrg = userRepository.save(User.builder()
                .email("organisateur.demo@eventnear.ma")
                .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                .firstName("Salma")
                .lastName("Bennani")
                .phone("0660001122")
                .role(UserRole.ORGANIZER)
                .active(true)
                .build());

        EventType mariage = eventTypes.get("mariage");
        if (mariage == null) {
            return;
        }

        Event event = Event.builder()
                .organizer(demoOrg)
                .eventType(mariage)
                .city(fes)
                .title("Mariage Salma & Youssef")
                .eventDate(LocalDate.now().plusDays(45))
                .guestCount(180)
                .totalBudget(new BigDecimal("35000"))
                .description("Réception familiale à Fès")
                .status(EventStatus.PLANNING)
                .build();

        for (String slug : List.of("salle", "traiteur", "dj-animation", "photo-video")) {
            Category category = categories.get(slug);
            if (category != null) {
                event.getServices().add(EventService.builder()
                        .event(event)
                        .category(category)
                        .status(EventServiceStatus.TO_SEARCH)
                        .build());
            }
        }
        eventRepository.save(event);
    }

    private void seedSecondaryOffers(Map<String, Category> categories) {
        ensureSecondaryOffer(
                "palais.zellige@demo.eventnear.ma", categories.get("salle"),
                "Formule Journée Séminaire & Conférence",
                "Espace modulable jusqu'à 200 places, vidéoprojecteur HD, sonorisation micros, pause café d'accueil et parking surveillé.",
                PriceType.FIXED, new BigDecimal("7500"), null,
                List.of("/images/audiovisuel.jpg", "/images/salle.jpg")
        );
        ensureSecondaryOffer(
                "dar.elkaram@demo.eventnear.ma", categories.get("traiteur"),
                "Buffet Cocktail & Fiançailles (par invité)",
                "Canapés salés chauds et froids, brochettes grillées, assortiment de pâtisseries fines, thé à la menthe et équipe en salle.",
                PriceType.PER_GUEST, new BigDecimal("115"), new BigDecimal("150"),
                List.of("/images/patisserie.jpg", "/images/traiteur.jpg")
        );
        ensureSecondaryOffer(
                "dj.atlas@demo.eventnear.ma", categories.get("dj-animation"),
                "Animation Cocktail & Vin d'honneur",
                "Sonorisation extérieure discrète, sélection musicale lounge et orientale, micro sans fil et installation 2h avant.",
                PriceType.FIXED, new BigDecimal("1800"), null,
                List.of("/images/audiovisuel.jpg")
        );
        ensureSecondaryOffer(
                "studio.lumiere@demo.eventnear.ma", categories.get("photo-video"),
                "Séance Couple & Préparatifs",
                "1 photographe dédié, 120 photos retouchées haute définition, livraison express en 72h et galerie privée sécurisée.",
                PriceType.FIXED, new BigDecimal("2000"), null,
                List.of("/images/photo-video.jpg")
        );
    }

    private void seedDemoAvailabilities() {
        LocalDate nextSat = nextSaturday(LocalDate.now());
        ensureDemoAvailabilities("palais.zellige@demo.eventnear.ma", List.of(
                new DemoDate(nextSat.plusWeeks(1), AvailabilityStatus.BOOKED, "Mariage privé"),
                new DemoDate(nextSat.plusWeeks(3), AvailabilityStatus.BOOKED, "Réception familiale"),
                new DemoDate(nextSat.plusWeeks(4).minusDays(1), AvailabilityStatus.BLOCKED_MANUAL, "Maintenance salle")
        ));
        ensureDemoAvailabilities("dar.elkaram@demo.eventnear.ma", List.of(
                new DemoDate(nextSat, AvailabilityStatus.BOOKED, "Dîner de gala"),
                new DemoDate(nextSat.plusWeeks(2), AvailabilityStatus.BOOKED, "Mariage Fès"),
                new DemoDate(nextSat.plusWeeks(4), AvailabilityStatus.BLOCKED_MANUAL, "Complet sur cette date")
        ));
        ensureDemoAvailabilities("dj.atlas@demo.eventnear.ma", List.of(
                new DemoDate(nextSat.plusWeeks(1), AvailabilityStatus.BOOKED, "Soirée mariage"),
                new DemoDate(nextSat.plusWeeks(3).minusDays(1), AvailabilityStatus.BLOCKED_MANUAL, "Indisponible")
        ));
        ensureDemoAvailabilities("studio.lumiere@demo.eventnear.ma", List.of(
                new DemoDate(nextSat.plusWeeks(2), AvailabilityStatus.BOOKED, "Reportage mariage")
        ));
    }

    private void seedDemoReviews(City fes, Map<String, EventType> eventTypes) {
        EventType mariage = eventTypes.get("mariage");
        if (mariage == null) {
            return;
        }

        User revOrg1 = findOrCreateDemoOrganizer("amine.benjelloun@demo.eventnear.ma", "Amine", "Benjelloun", "0661010203");
        User revOrg2 = findOrCreateDemoOrganizer("nadia.kettani@demo.eventnear.ma", "Nadia", "Kettani", "0662020304");
        User revOrg3 = findOrCreateDemoOrganizer("youssef.elidrissi@demo.eventnear.ma", "Youssef", "El Idrissi", "0663030405");

        ensureDemoReviews("palais.zellige@demo.eventnear.ma", fes, mariage, List.of(
                new DemoReview(revOrg1, "Mariage Amine & Houda", 42, (short) 5,
                        "On a fêté notre mariage ici le mois dernier et tout s'est super bien passé. La salle est belle, bien climatisée, et le parking surveillé a vraiment aidé nos invités venus de loin."),
                new DemoReview(revOrg2, "Fiançailles Nadia & Karim", 28, (short) 5,
                        "On était presque 260 personnes et on ne s'est jamais sentis à l'étroit. Karim a été disponible avant et pendant la soirée, tout ce qu'on avait convenu sur le devis a été respecté."),
                new DemoReview(revOrg3, "Réception famille El Idrissi", 16, (short) 4,
                        "Très belle salle sur la route d'Imouzzer, facile à trouver et la loge mariés est spacieuse. Petit retard au début pour la mise en place mais l'équipe a vite rattrapé le coup.")
        ));

        ensureDemoReviews("dar.elkaram@demo.eventnear.ma", fes, mariage, List.of(
                new DemoReview(revOrg1, "Dîner Mariage Benjelloun", 50, (short) 5,
                        "Tout est arrivé chaud à table pour nos 220 invités, la pastilla au poulet et le méchoui étaient vraiment réussis. Les serveurs étaient rapides et très polis avec les familles."),
                new DemoReview(revOrg2, "Réception Kettani", 24, (short) 5,
                        "Très bon accueil dès la dégustation. Le soir du mariage, le service du thé et des gâteaux a beaucoup plu à nos parents et à nos invités, on n'a eu que des compliments."),
                new DemoReview(revOrg3, "Dîner Anniversaire Fès", 12, (short) 5,
                        "On avait fait une dégustation deux semaines avant pour ajuster le menu et le tarif par personne était clair dès le départ. Le jour J, les tables étaient super bien dressées et tout le monde s'est régalé.")
        ));

        ensureDemoReviews("dj.atlas@demo.eventnear.ma", fes, mariage, List.of(
                new DemoReview(revOrg1, "Soirée Mariage Amine", 36, (short) 5,
                        "Mehdi a mis une super ambiance jusqu'à la fin de la soirée, en passant du chaabi à l'oriental puis aux sons plus récents au bon moment. Les lumières ont vraiment habillé la salle."),
                new DemoReview(revOrg2, "Fiançailles Ville Nouvelle", 19, (short) 4,
                        "Installé bien avant l'arrivée des premiers invités pour tester le son. Il a bien suivi nos demandes de morceaux, la piste ne s'est presque jamais vidée.")
        ));

        ensureDemoReviews("studio.lumiere@demo.eventnear.ma", fes, mariage, List.of(
                new DemoReview(revOrg1, "Reportage Mariage Fès", 33, (short) 5,
                        "Yasmine et son équipe nous ont mis à l'aise dès les préparatifs. Ils se font oublier pendant la soirée et les photos qu'on a reçues sont naturelles, sans poses forcées."),
                new DemoReview(revOrg3, "Cérémonie El Idrissi", 14, (short) 4,
                        "On a reçu le lien de la galerie plus vite que prévu. Les photos de nuit dans la salle rendent vraiment bien, merci encore à l'équipe.")
        ));
    }

    private void syncRatingsFromRealReviews() {
        for (ProfessionalProfile profile : profileRepository.findAll()) {
            reviewService.recalculateProfessionalRating(profile);
        }
    }

    private void seedActiveDemoJourney() {
        User salma = userRepository.findByEmailIgnoreCase("organisateur.demo@eventnear.ma").orElse(null);
        if (salma == null) {
            return;
        }

        List<Event> salmaEvents = eventRepository.findByOrganizerIdOrderByEventDateAsc(salma.getId());
        if (salmaEvents.isEmpty()) {
            return;
        }
        Event wedding = salmaEvents.get(0);

        ProfessionalProfile traiteur = profileRepository.findByUserEmailIgnoreCase("dar.elkaram@demo.eventnear.ma").orElse(null);
        if (traiteur != null && !favoriteRepository.existsByOrganizerIdAndProfessionalId(salma.getId(), traiteur.getId())) {
            favoriteRepository.save(Favorite.builder().organizer(salma).professional(traiteur).build());
        }

        if (!quoteRequestRepository.findByEventIdOrderByCreatedAtDesc(wedding.getId()).isEmpty()) {
            return;
        }

        Map<String, EventService> servicesBySlug = indexEventServicesBySlug(wedding);
        seedPendingSalleProposal(salma, wedding, servicesBySlug.get("salle"));
        seedSentTraiteurQuote(salma, wedding, servicesBySlug.get("traiteur"), traiteur);
        seedConfirmedDjBooking(salma, wedding, servicesBySlug.get("dj-animation"));
    }

    private void seedPendingSalleProposal(User salma, Event wedding, EventService salleNeed) {
        ProfessionalProfile palais = profileRepository.findByUserEmailIgnoreCase("palais.zellige@demo.eventnear.ma").orElse(null);
        if (salleNeed == null || palais == null) {
            return;
        }

        ServiceOffering mainOffer = findPrimaryService(palais.getId());
        QuoteRequest quoteRequest = quoteRequestRepository.save(QuoteRequest.builder()
                .event(wedding)
                .eventService(salleNeed)
                .organizer(salma)
                .professional(palais)
                .service(mainOffer)
                .requestedDate(wedding.getEventDate())
                .guestCount(wedding.getGuestCount())
                .budgetHint(new BigDecimal("12000"))
                .message("Bonjour, nous souhaitons réserver la salle complète pour notre réception familiale à Fès.")
                .status(QuoteRequestStatus.QUOTED)
                .build());

        Proposal proposal = proposalRepository.save(Proposal.builder()
                .quoteRequest(quoteRequest)
                .professional(palais)
                .proposedPrice(new BigDecimal("12000"))
                .includedServices("Location salle complète jusqu'à 350 invités, climatisation, parking privé surveillé, loge mariés et sonorisation de base.")
                .conditions("Acompte de 30 % à la confirmation, solde 7 jours avant la réception.")
                .validUntil(LocalDate.now().plusDays(14))
                .status(ProposalStatus.PENDING)
                .build());

        salleNeed.setStatus(EventServiceStatus.PROPOSAL_RECEIVED);
        eventServiceRepository.save(salleNeed);

        notificationService.notify(
                salma,
                "PROPOSAL_RECEIVED",
                "Nouveau devis reçu",
                "Palais Zellige Fès vous a envoyé une proposition de 12 000 DH pour Mariage Salma & Youssef.",
                "PROPOSAL",
                proposal.getId()
        );
    }

    private void seedSentTraiteurQuote(User salma, Event wedding, EventService traiteurNeed, ProfessionalProfile traiteur) {
        if (traiteurNeed == null || traiteur == null) {
            return;
        }

        ServiceOffering mainOffer = findPrimaryService(traiteur.getId());
        QuoteRequest quoteRequest = quoteRequestRepository.save(QuoteRequest.builder()
                .event(wedding)
                .eventService(traiteurNeed)
                .organizer(salma)
                .professional(traiteur)
                .service(mainOffer)
                .requestedDate(wedding.getEventDate())
                .guestCount(wedding.getGuestCount())
                .budgetHint(new BigDecimal("18000"))
                .message("Bonjour, pourriez-vous nous proposer votre Menu Mariage Royal pour 180 invités ?")
                .status(QuoteRequestStatus.SENT)
                .build());

        traiteurNeed.setStatus(EventServiceStatus.QUOTE_REQUESTED);
        eventServiceRepository.save(traiteurNeed);

        notificationService.notify(
                traiteur.getUser(),
                "QUOTE_REQUEST_RECEIVED",
                "Nouvelle demande de devis",
                "Salma Bennani souhaite un devis pour Mariage Salma & Youssef (180 invités).",
                "QUOTE_REQUEST",
                quoteRequest.getId()
        );
    }

    private void seedConfirmedDjBooking(User salma, Event wedding, EventService djNeed) {
        ProfessionalProfile dj = profileRepository.findByUserEmailIgnoreCase("dj.atlas@demo.eventnear.ma").orElse(null);
        if (djNeed == null || dj == null) {
            return;
        }

        ServiceOffering mainOffer = findPrimaryService(dj.getId());
        QuoteRequest quoteRequest = quoteRequestRepository.save(QuoteRequest.builder()
                .event(wedding)
                .eventService(djNeed)
                .organizer(salma)
                .professional(dj)
                .service(mainOffer)
                .requestedDate(wedding.getEventDate())
                .guestCount(wedding.getGuestCount())
                .budgetHint(new BigDecimal("3000"))
                .message("Pack soirée DJ + lumière pour notre mariage à Fès.")
                .status(QuoteRequestStatus.QUOTED)
                .build());

        Proposal proposal = proposalRepository.save(Proposal.builder()
                .quoteRequest(quoteRequest)
                .professional(dj)
                .proposedPrice(new BigDecimal("3000"))
                .includedServices("Installation son et lumière complète, DJ jusqu'à 4h et micros sans fil.")
                .conditions("Solde le jour de l'événement.")
                .validUntil(LocalDate.now().plusDays(20))
                .status(ProposalStatus.ACCEPTED)
                .build());

        Booking booking = bookingRepository.save(Booking.builder()
                .proposal(proposal)
                .event(wedding)
                .eventService(djNeed)
                .organizer(salma)
                .professional(dj)
                .service(mainOffer)
                .agreedPrice(new BigDecimal("3000"))
                .eventDate(wedding.getEventDate())
                .status(BookingStatus.CONFIRMED)
                .confirmedAt(Instant.now().minus(2, ChronoUnit.DAYS))
                .build());

        historyRepository.save(BookingStatusHistory.builder()
                .booking(booking)
                .previousStatus(null)
                .newStatus(BookingStatus.PENDING_CONFIRMATION)
                .changedBy(salma)
                .reason("Proposition acceptée par l'organisateur")
                .build());

        historyRepository.save(BookingStatusHistory.builder()
                .booking(booking)
                .previousStatus(BookingStatus.PENDING_CONFIRMATION)
                .newStatus(BookingStatus.CONFIRMED)
                .changedBy(dj.getUser())
                .reason("Disponibilité confirmée par DJ Atlas Fès")
                .build());

        if (!availabilityRepository.existsByProfessionalIdAndUnavailableDate(dj.getId(), wedding.getEventDate())) {
            availabilityRepository.save(Availability.builder()
                    .professional(dj)
                    .unavailableDate(wedding.getEventDate())
                    .status(AvailabilityStatus.BOOKED)
                    .bookingId(booking.getId())
                    .note("Réservation confirmée : " + wedding.getTitle())
                    .build());
        }

        djNeed.setStatus(EventServiceStatus.CONFIRMED);
        eventServiceRepository.save(djNeed);
    }

    private void attachMissingDemoImages() {
        List<ServiceOffering> demoServices = new ArrayList<>();
        for (ServiceOffering service : serviceRepository.findAll()) {
            if (Boolean.TRUE.equals(service.getIsDemo())) {
                demoServices.add(service);
            }
        }

        int updated = 0;
        for (ServiceOffering service : demoServices) {
            List<String> urls = DEMO_IMAGES_BY_CATEGORY.getOrDefault(service.getCategory().getSlug(), List.of());
            if (urls.isEmpty()) {
                continue;
            }
            boolean isPrimaryCover = service.getImages().isEmpty()
                    || urls.get(0).equals(service.getImages().get(0).getImageUrl());
            if (!isPrimaryCover) {
                continue;
            }
            if (addImagesIfMissing(service, urls)) {
                updated++;
            }
        }

        if (updated > 0) {
            serviceRepository.saveAll(demoServices);
            log.info("Galerie de démonstration complétée pour {} prestation(s).", updated);
        }
    }

    private boolean addImagesIfMissing(ServiceOffering service, List<String> imageUrls) {
        Set<String> existingUrls = new HashSet<>();
        for (ServiceImage image : service.getImages()) {
            existingUrls.add(image.getImageUrl());
        }

        int order = service.getImages().size();
        boolean changed = false;
        for (String url : imageUrls) {
            if (!existingUrls.contains(url)) {
                service.getImages().add(ServiceImage.builder()
                        .service(service)
                        .imageUrl(url)
                        .displayOrder(order)
                        .isCover(order == 0)
                        .build());
                order++;
                changed = true;
            }
        }
        return changed;
    }

    private void ensureSecondaryOffer(
            String proEmail, Category category, String title, String description,
            PriceType priceType, BigDecimal minPrice, BigDecimal maxPrice, List<String> imageUrls
    ) {
        if (category == null) {
            return;
        }
        ProfessionalProfile profile = profileRepository.findByUserEmailIgnoreCase(proEmail).orElse(null);
        if (profile == null) {
            return;
        }

        for (ServiceOffering existing : serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profile.getId())) {
            if (title.equalsIgnoreCase(existing.getTitle())) {
                return;
            }
        }

        ServiceOffering offering = ServiceOffering.builder()
                .professional(profile)
                .category(category)
                .title(title)
                .description(description)
                .priceType(priceType)
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .priceUpdatedAt(Instant.now())
                .active(true)
                .isDemo(true)
                .build();

        addImagesIfMissing(offering, imageUrls);
        serviceRepository.save(offering);
    }

    private void ensureDemoAvailabilities(String proEmail, List<DemoDate> dates) {
        ProfessionalProfile profile = profileRepository.findByUserEmailIgnoreCase(proEmail).orElse(null);
        if (profile == null) {
            return;
        }
        if (!availabilityRepository.findByProfessionalIdOrderByUnavailableDateAsc(profile.getId()).isEmpty()) {
            return;
        }

        for (DemoDate item : dates) {
            if (!availabilityRepository.existsByProfessionalIdAndUnavailableDate(profile.getId(), item.date())) {
                availabilityRepository.save(Availability.builder()
                        .professional(profile)
                        .unavailableDate(item.date())
                        .status(item.status())
                        .note(item.note())
                        .build());
            }
        }
    }

    private User findOrCreateDemoOrganizer(String email, String firstName, String lastName, String phone) {
        User existing = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (existing != null) {
            return existing;
        }
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                .firstName(firstName)
                .lastName(lastName)
                .phone(phone)
                .role(UserRole.ORGANIZER)
                .active(true)
                .build());
    }

    private void ensureDemoReviews(String proEmail, City fes, EventType eventType, List<DemoReview> demoReviews) {
        ProfessionalProfile profile = profileRepository.findByUserEmailIgnoreCase(proEmail).orElse(null);
        if (profile == null) {
            return;
        }
        if (!reviewRepository.findByProfessionalIdAndModerationStatusOrderByCreatedAtDesc(
                profile.getId(), ModerationStatus.PUBLISHED).isEmpty()) {
            return;
        }

        ServiceOffering primaryService = findPrimaryService(profile.getId());
        if (primaryService == null) {
            return;
        }

        int demoGuests = 180;
        BigDecimal unitPrice = primaryService.getMinPrice() != null ? primaryService.getMinPrice() : new BigDecimal("5000");
        BigDecimal basePrice = primaryService.getPriceType() == PriceType.PER_GUEST
                ? unitPrice.multiply(BigDecimal.valueOf(demoGuests))
                : unitPrice;

        for (DemoReview item : demoReviews) {
            LocalDate pastDate = LocalDate.now().minusDays(item.daysAgo());
            Event event = eventRepository.save(Event.builder()
                    .organizer(item.organizer())
                    .eventType(eventType)
                    .city(fes)
                    .title(item.eventTitle())
                    .eventDate(pastDate)
                    .guestCount(demoGuests)
                    .totalBudget(basePrice.multiply(new BigDecimal("2")))
                    .status(EventStatus.COMPLETED)
                    .build());

            EventService eventService = eventServiceRepository.save(EventService.builder()
                    .event(event)
                    .category(primaryService.getCategory())
                    .allocatedBudget(basePrice)
                    .status(EventServiceStatus.CONFIRMED)
                    .build());

            QuoteRequest quote = quoteRequestRepository.save(QuoteRequest.builder()
                    .event(event)
                    .eventService(eventService)
                    .organizer(item.organizer())
                    .professional(profile)
                    .service(primaryService)
                    .requestedDate(pastDate)
                    .guestCount(demoGuests)
                    .budgetHint(basePrice)
                    .message("Demande de devis pour " + item.eventTitle())
                    .status(QuoteRequestStatus.QUOTED)
                    .build());

            Proposal proposal = proposalRepository.save(Proposal.builder()
                    .quoteRequest(quote)
                    .professional(profile)
                    .proposedPrice(basePrice)
                    .includedServices(primaryService.getTitle())
                    .validUntil(pastDate.minusDays(7))
                    .status(ProposalStatus.ACCEPTED)
                    .build());

            Instant completedAt = Instant.now().minus(Math.max(1, item.daysAgo() - 1), ChronoUnit.DAYS);
            Booking booking = bookingRepository.save(Booking.builder()
                    .proposal(proposal)
                    .event(event)
                    .eventService(eventService)
                    .organizer(item.organizer())
                    .professional(profile)
                    .service(primaryService)
                    .agreedPrice(basePrice)
                    .eventDate(pastDate)
                    .status(BookingStatus.COMPLETED)
                    .confirmedAt(completedAt.minus(20, ChronoUnit.DAYS))
                    .completedAt(completedAt)
                    .build());

            reviewRepository.save(Review.builder()
                    .booking(booking)
                    .organizer(item.organizer())
                    .professional(profile)
                    .rating(item.rating())
                    .comment(item.comment())
                    .moderationStatus(ModerationStatus.PUBLISHED)
                    .build());
        }
    }

    private ServiceOffering findPrimaryService(Long profileId) {
        ServiceOffering oldest = null;
        for (ServiceOffering service : serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profileId)) {
            if (oldest == null || service.getId() < oldest.getId()) {
                oldest = service;
            }
        }
        return oldest;
    }

    private Map<String, City> loadCitiesByName() {
        Map<String, City> map = new HashMap<>();
        for (City city : cityRepository.findAll()) {
            map.putIfAbsent(city.getName(), city);
        }
        return map;
    }

    private Map<String, Category> loadCategoriesBySlug() {
        Map<String, Category> map = new HashMap<>();
        for (Category category : categoryRepository.findAll()) {
            map.putIfAbsent(category.getSlug(), category);
        }
        return map;
    }

    private Map<String, EventType> loadEventTypesBySlug() {
        Map<String, EventType> map = new HashMap<>();
        for (EventType eventType : eventTypeRepository.findAll()) {
            map.putIfAbsent(eventType.getSlug(), eventType);
        }
        return map;
    }

    private Map<String, EventService> indexEventServicesBySlug(Event event) {
        Map<String, EventService> map = new HashMap<>();
        for (EventService service : event.getServices()) {
            map.putIfAbsent(service.getCategory().getSlug(), service);
        }
        return map;
    }

    private List<City> listExistingCities(City... cities) {
        List<City> result = new ArrayList<>();
        for (City city : cities) {
            if (city != null) {
                result.add(city);
            }
        }
        return result;
    }

    private LocalDate nextSaturday(LocalDate from) {
        LocalDate date = from.plusDays(1);
        while (date.getDayOfWeek() != DayOfWeek.SATURDAY) {
            date = date.plusDays(1);
        }
        return date;
    }

    private record DemoProvider(
            String email, String firstName, String lastName, String phone,
            String businessName, String description, City primaryCity, String address, String instagram,
            List<City> extraAreas, Category category, String serviceTitle, String serviceDescription,
            PriceType priceType, BigDecimal minPrice, BigDecimal maxPrice, VerificationStatus verificationStatus
    ) {}

    private record DemoDate(LocalDate date, AvailabilityStatus status, String note) {}

    private record DemoReview(User organizer, String eventTitle, int daysAgo, short rating, String comment) {}
}
