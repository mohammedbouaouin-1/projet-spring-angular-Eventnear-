package ma.eventnear.repository;

import ma.eventnear.domain.entity.Proposal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProposalRepository extends JpaRepository<Proposal, Long> {
    Optional<Proposal> findByQuoteRequestId(Long quoteRequestId);
    List<Proposal> findByQuoteRequestEventIdOrderByCreatedAtDesc(Long eventId);
    List<Proposal> findByProfessionalIdOrderByCreatedAtDesc(Long professionalId);
    Optional<Proposal> findByIdAndQuoteRequestOrganizerId(Long id, Long organizerId);
    Optional<Proposal> findByIdAndProfessionalId(Long id, Long professionalId);
    long countByProfessionalId(Long professionalId);
}
