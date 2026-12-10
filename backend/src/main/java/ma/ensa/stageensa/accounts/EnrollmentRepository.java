package ma.ensa.stageensa.accounts;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    Optional<Enrollment> findByStudentIdAndYearId(Long studentId, Long yearId);
}
