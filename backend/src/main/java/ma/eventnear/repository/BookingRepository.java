package ma.eventnear.repository;

import ma.eventnear.domain.entity.Booking;
import ma.eventnear.domain.enums.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByEventIdOrderByCreatedAtDesc(Long eventId);
    List<Booking> findByProfessionalIdOrderByEventDateAsc(Long professionalId);
    List<Booking> findByOrganizerIdOrderByEventDateAsc(Long organizerId);
    List<Booking> findByEventServiceId(Long eventServiceId);
    Optional<Booking> findByIdAndProfessionalId(Long id, Long professionalId);
    Optional<Booking> findByIdAndOrganizerId(Long id, Long organizerId);
    boolean existsByEventServiceIdAndStatusIn(Long eventServiceId, List<BookingStatus> statuses);
    long countByStatus(BookingStatus status);
    long countByProfessionalIdAndStatus(Long professionalId, BookingStatus status);
}
