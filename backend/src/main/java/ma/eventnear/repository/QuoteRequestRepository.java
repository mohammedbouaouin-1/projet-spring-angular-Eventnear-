package ma.eventnear.repository;

import ma.eventnear.domain.entity.QuoteRequest;
import ma.eventnear.domain.enums.QuoteRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuoteRequestRepository extends JpaRepository<QuoteRequest, Long> {
    List<QuoteRequest> findByEventIdOrderByCreatedAtDesc(Long eventId);
    List<QuoteRequest> findByProfessionalIdOrderByCreatedAtDesc(Long professionalId);
    Optional<QuoteRequest> findByIdAndProfessionalId(Long id, Long professionalId);
    boolean existsByEventServiceIdAndProfessionalIdAndStatusIn(
            Long eventServiceId,
            Long professionalId,
            List<QuoteRequestStatus> statuses
    );
    long countByProfessionalId(Long professionalId);
}
