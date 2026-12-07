package ma.eventnear.repository;

import ma.eventnear.domain.entity.ProfessionalProfile;
import ma.eventnear.domain.enums.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProfessionalProfileRepository extends JpaRepository<ProfessionalProfile, Long> {
    Optional<ProfessionalProfile> findByUserId(Long userId);
    Optional<ProfessionalProfile> findByUserEmailIgnoreCase(String email);
    long countByVerificationStatus(VerificationStatus status);
}
