package ma.eventnear.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.eventnear.domain.entity.*;
import ma.eventnear.domain.enums.*;
import ma.eventnear.repository.*;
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
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class DemoDataSeeder implements CommandLineRunner {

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

    private static final Map<String, List<String>> DEMO_IMAGES_BY_CATEGORY = Map.of(
            "salle", List.of("/images/salle.jpg", "/images/hero-fes.jpg", "/images/decoration.jpg"),
            "traiteur", List.of("/images/traiteur.jpg", "/images/patisserie.jpg", "/images/hero-fes.jpg"),
            "dj-animation", List.of("/images/dj-animation.jpg", "/images/audiovisuel.jpg", "/images/hero-fes.jpg"),
            "photo-video", List.of("/images/photo-video.jpg", "/images/hero-fes.jpg", "/images/salle.jpg"),
            "decoration", List.of("/images/decoration.jpg", "/images/salle.jpg", "/images/hero-fes.jpg")
    );

    @Value("${app.seed.demo-enabled:true}")
    private boolean demoEnabled;

    @Override
    @Transactional
    public void run(String... args) {
        if (!demoEnabled) {
            return;
        }
        Map<String, City> cities = cityRepository.findAll().stream()
                .collect(Collectors.toMap(City::getName, Function.identity(), (a, b) -> a));
        Map<String, Category> categories = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(Category::getSlug, Function.identity(), (a, b) -> a));
        Map<String, EventType> eventTypes = eventTypeRepository.findAll().stream()
                .collect(Collectors.toMap(EventType::getSlug, Function.identity(), (a, b) -> a));

        City fes = cities.get("Fès");
        if (fes == null || categories.isEmpty()) {
            return;
        }

        if (profileRepository.count() == 0) {
            City meknes = cities.get("Meknès");
            City ifrane = cities.get("Ifrane");

            seedPro(
                    "palais.zellige@demo.eventnear.ma", "Karim", "Tazi", "0661102030",
                    "Palais Zellige Fès",
                    "Salle de réception traditionnelle et moderne pouvant accueillir jusqu'à 350 invités au cœur de Fès.",
                    fes, "Route d'Imouzzer, Fès", "@palaiszellige",
                    meknes != null ? List.of(meknes) : List.of(),
                    categories.get("salle"), "Location Salle Complète (Soirée)",
                    "Salle climatisée, parking privé, loge mariés et sonorisation de base.",
                    PriceType.FIXED, new BigDecimal("12000"), null,
                    VerificationStatus.VERIFIED, BigDecimal.ZERO, 0
            );

            seedPro(
                    "dar.elkaram@demo.eventnear.ma", "Fatima", "Fassi", "0662203040",
                    "Traiteur Dar El Karam",
                    "Gastronomie marocaine authentique pour mariages, fiançailles et séminaires d'entreprise.",
                    fes, "Ville Nouvelle, Fès", "@traiteurdarelkaram",
                    meknes != null && ifrane != null ? List.of(meknes, ifrane) : List.of(),
                    categories.get("traiteur"), "Menu Mariage Royal (par invité)",
                    "Entrées variées, pastilla, méchoui, fruits de saison, thé et pâtisseries marocaines avec service complet.",
                    PriceType.PER_GUEST, new BigDecimal("180"), new BigDecimal("260"),
                    VerificationStatus.VERIFIED, BigDecimal.ZERO, 0
            );

            seedPro(
                    "dj.atlas@demo.eventnear.ma", "Mehdi", "Alaoui", "0663304050",
                    "DJ Atlas Fès",
                    "Animation musicale généraliste, chaabi, orientale et internationale avec éclairage scénique.",
                    fes, "Champs de Course, Fès", "@djatlasfes",
                    meknes != null ? List.of(meknes) : List.of(),
                    categories.get("dj-animation"), "Pack Soirée DJ + Lumière",
                    "Installation complète, DJ jusqu'à 4h, jeux de lumières et micros sans fil.",
                    PriceType.FIXED, new BigDecimal("3000"), null,
                    VerificationStatus.VERIFIED, BigDecimal.ZERO, 0
            );

            seedPro(
                    "studio.lumiere@demo.eventnear.ma", "Yasmine", "Berrada", "0664405060",
                    "Studio Lumière Médina",
                    "Reportage photo et film 4K pour mariages, graduations et conférences.",
                    fes, "Avenue Hassan II, Fès", "@studiolumierefes",
                    ifrane != null ? List.of(ifrane) : List.of(),
                    categories.get("photo-video"), "Couverture Photo & Vidéo Journée",
                    "2 opérateurs, 300 photos retouchées, film monté 4K et galerie privée.",
                    PriceType.STARTING_FROM, new BigDecimal("3500"), new BigDecimal("6000"),
                    VerificationStatus.VERIFIED, BigDecimal.ZERO, 0
            );

            seedPro(
                    "fes.decor@demo.eventnear.ma", "Sanae", "Chraibi", "0665506070",
                    "Fès Décor & Fleurs",
                    "Scénographie florale, tables d'honneur, arches et éclairage d'ambiance sur mesure.",
                    fes, "Quartier Atlas, Fès", "@fesdecorfleurs",
                    List.of(),
                    categories.get("decoration"), "Décoration Salle & Tables d'honneur",
                    "Compositions florales fraîches, chemins de table, éclairage tamisé et coin photo.",
                    PriceType.INDICATIVE, new BigDecimal("4500"), new BigDecimal("8000"),
                    VerificationStatus.PENDING, BigDecimal.ZERO, 0
            );

            if (!userRepository.existsByEmailIgnoreCase("organisateur.demo@eventnear.ma")) {
                User demoOrg = userRepository.save(User.builder()
                        .email("organisateur.demo@eventnear.ma")
                        .passwordHash(passwordEncoder.encode("Demo1234!"))
                        .firstName("Salma")
                        .lastName("Bennani")
                        .phone("0660001122")
                        .role(UserRole.ORGANIZER)
                        .active(true)
                        .build());

                EventType mariage = eventTypes.get("mariage");
                if (mariage != null) {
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
                        Category cat = categories.get(slug);
                        if (cat != null) {
                            event.getServices().add(EventService.builder()
                                    .event(event)
                                    .category(cat)
                                    .status(EventServiceStatus.TO_SEARCH)
                                    .build());
                        }
                    }
                    eventRepository.save(event);
                }
            }

            log.info("Données de démonstration pour Fès initialisées (5 prestataires + 1 organisateur démo).");
        }

        enrichDemoProviders(fes, categories, eventTypes);
    }

    private void seedPro(
            String email, String firstName, String lastName, String phone,
            String businessName, String description, City primaryCity, String address, String instagram,
            List<City> extraAreas, Category category, String serviceTitle, String serviceDesc,
            PriceType priceType, BigDecimal minPrice, BigDecimal maxPrice,
            VerificationStatus verificationStatus, BigDecimal avgRating, int reviewCount
    ) {
        if (category == null || userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }

        User user = userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode("Demo1234!"))
                .firstName(firstName)
                .lastName(lastName)
                .phone(phone)
                .role(UserRole.PROFESSIONAL)
                .active(true)
                .build());

        ProfessionalProfile profile = ProfessionalProfile.builder()
                .user(user)
                .businessName(businessName)
                .description(description)
                .primaryCity(primaryCity)
                .address(address)
                .instagramHandle(instagram)
                .verificationStatus(verificationStatus)
                .verifiedAt(verificationStatus == VerificationStatus.VERIFIED ? Instant.now() : null)
                .averageRating(avgRating)
                .reviewCount(reviewCount)
                .isDemo(true)
                .build();

        for (City city : extraAreas) {
            profile.getAreas().add(ProfessionalArea.builder()
                    .professional(profile)
                    .city(city)
                    .travelFee(new BigDecimal("400"))
                    .build());
        }

        ProfessionalProfile savedProfile = profileRepository.save(profile);

        ServiceOffering offering = ServiceOffering.builder()
                .professional(savedProfile)
                .category(category)
                .title(serviceTitle)
                .description(serviceDesc)
                .priceType(priceType)
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .priceUpdatedAt(Instant.now())
                .active(true)
                .isDemo(true)
                .build();

        attachImages(offering);
        serviceRepository.save(offering);
    }

    private void enrichDemoProviders(City fes, Map<String, Category> categories, Map<String, EventType> eventTypes) {
        attachMissingDemoImages();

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

        LocalDate nextSat = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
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

        EventType mariage = eventTypes.get("mariage");
        if (mariage != null) {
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

        syncRatingsFromRealReviews();
        seedActiveDemoJourney();
    }

    private void syncRatingsFromRealReviews() {
        for (ProfessionalProfile profile : profileRepository.findAll()) {
            reviewService.recalculateProfessionalRating(profile);
        }
    }

    private void seedActiveDemoJourney() {
        userRepository.findByEmailIgnoreCase("organisateur.demo@eventnear.ma").ifPresent(salma -> {
            List<Event> salmaEvents = eventRepository.findByOrganizerIdOrderByEventDateAsc(salma.getId());
            if (salmaEvents.isEmpty()) return;
            Event wedding = salmaEvents.get(0);

            profileRepository.findByUserEmailIgnoreCase("dar.elkaram@demo.eventnear.ma").ifPresent(traiteur -> {
                if (!favoriteRepository.existsByOrganizerIdAndProfessionalId(salma.getId(), traiteur.getId())) {
                    favoriteRepository.save(Favorite.builder()
                            .organizer(salma)
                            .professional(traiteur)
                            .build());
                }
            });

            if (!quoteRequestRepository.findByEventIdOrderByCreatedAtDesc(wedding.getId()).isEmpty()) {
                return;
            }

            Map<String, EventService> servicesBySlug = wedding.getServices().stream()
                    .collect(Collectors.toMap(es -> es.getCategory().getSlug(), Function.identity(), (a, b) -> a));

            EventService salleNeed = servicesBySlug.get("salle");
            if (salleNeed != null) {
                profileRepository.findByUserEmailIgnoreCase("palais.zellige@demo.eventnear.ma").ifPresent(palais -> {
                    ServiceOffering mainOffer = findPrimaryService(palais.getId());
                    QuoteRequest qr = quoteRequestRepository.save(QuoteRequest.builder()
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
                            .quoteRequest(qr)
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
                });
            }

            EventService traiteurNeed = servicesBySlug.get("traiteur");
            if (traiteurNeed != null) {
                profileRepository.findByUserEmailIgnoreCase("dar.elkaram@demo.eventnear.ma").ifPresent(traiteur -> {
                    ServiceOffering mainOffer = findPrimaryService(traiteur.getId());
                    QuoteRequest qr = quoteRequestRepository.save(QuoteRequest.builder()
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
                            qr.getId()
                    );
                });
            }

            EventService djNeed = servicesBySlug.get("dj-animation");
            if (djNeed != null) {
                profileRepository.findByUserEmailIgnoreCase("dj.atlas@demo.eventnear.ma").ifPresent(dj -> {
                    ServiceOffering mainOffer = findPrimaryService(dj.getId());
                    QuoteRequest qr = quoteRequestRepository.save(QuoteRequest.builder()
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
                            .quoteRequest(qr)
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
                });
            }
        });
    }

    private void attachMissingDemoImages() {
        List<ServiceOffering> demoServices = serviceRepository.findAll().stream()
                .filter(s -> Boolean.TRUE.equals(s.getIsDemo()))
                .toList();
        int updated = 0;
        for (ServiceOffering service : demoServices) {
            List<String> urls = DEMO_IMAGES_BY_CATEGORY.getOrDefault(service.getCategory().getSlug(), List.of());
            if (urls.isEmpty()) continue;
            boolean isPrimaryCover = service.getImages().isEmpty()
                    || urls.get(0).equals(service.getImages().get(0).getImageUrl());
            if (!isPrimaryCover) continue;
            Set<String> existing = service.getImages().stream()
                    .map(ServiceImage::getImageUrl)
                    .collect(Collectors.toSet());
            int order = service.getImages().size();
            boolean changed = false;
            for (String url : urls) {
                if (!existing.contains(url)) {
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
            if (changed) {
                updated++;
            }
        }
        if (updated > 0) {
            serviceRepository.saveAll(demoServices);
            log.info("Galerie de démonstration complétée pour {} prestation(s).", updated);
        }
    }

    private void ensureSecondaryOffer(
            String proEmail, Category category, String title, String description,
            PriceType priceType, BigDecimal minPrice, BigDecimal maxPrice, List<String> imageUrls
    ) {
        if (category == null) return;
        profileRepository.findByUserEmailIgnoreCase(proEmail).ifPresent(profile -> {
            List<ServiceOffering> existing = serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profile.getId());
            boolean alreadyHas = existing.stream().anyMatch(s -> title.equalsIgnoreCase(s.getTitle()));
            if (alreadyHas) return;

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

            for (int i = 0; i < imageUrls.size(); i++) {
                offering.getImages().add(ServiceImage.builder()
                        .service(offering)
                        .imageUrl(imageUrls.get(i))
                        .displayOrder(i)
                        .isCover(i == 0)
                        .build());
            }
            serviceRepository.save(offering);
        });
    }

    private void ensureDemoAvailabilities(String proEmail, List<DemoDate> dates) {
        profileRepository.findByUserEmailIgnoreCase(proEmail).ifPresent(profile -> {
            if (!availabilityRepository.findByProfessionalIdOrderByUnavailableDateAsc(profile.getId()).isEmpty()) {
                return;
            }
            for (DemoDate d : dates) {
                if (!availabilityRepository.existsByProfessionalIdAndUnavailableDate(profile.getId(), d.date())) {
                    availabilityRepository.save(Availability.builder()
                            .professional(profile)
                            .unavailableDate(d.date())
                            .status(d.status())
                            .note(d.note())
                            .build());
                }
            }
        });
    }

    private User findOrCreateDemoOrganizer(String email, String firstName, String lastName, String phone) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode("Demo1234!"))
                .firstName(firstName)
                .lastName(lastName)
                .phone(phone)
                .role(UserRole.ORGANIZER)
                .active(true)
                .build()));
    }

    private void ensureDemoReviews(String proEmail, City fes, EventType eventType, List<DemoReview> demoReviews) {
        profileRepository.findByUserEmailIgnoreCase(proEmail).ifPresent(profile -> {
            if (!reviewRepository.findByProfessionalIdAndModerationStatusOrderByCreatedAtDesc(
                    profile.getId(), ModerationStatus.PUBLISHED).isEmpty()) {
                return;
            }
            ServiceOffering primaryService = findPrimaryService(profile.getId());
            if (primaryService == null) return;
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
                        .guestCount(180)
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
                        .guestCount(180)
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
        });
    }

    private void attachImages(ServiceOffering service) {
        List<String> urls = DEMO_IMAGES_BY_CATEGORY.getOrDefault(service.getCategory().getSlug(), List.of());
        for (int i = 0; i < urls.size(); i++) {
            service.getImages().add(ServiceImage.builder()
                    .service(service)
                    .imageUrl(urls.get(i))
                    .displayOrder(i)
                    .isCover(i == 0)
                    .build());
        }
    }

    private ServiceOffering findPrimaryService(Long profileId) {
        return serviceRepository.findByProfessionalIdOrderByCreatedAtDesc(profileId).stream()
                .min(Comparator.comparing(ServiceOffering::getId))
                .orElse(null);
    }

    private record DemoDate(LocalDate date, AvailabilityStatus status, String note) {}

    private record DemoReview(User organizer, String eventTitle, int daysAgo, short rating, String comment) {}
}
