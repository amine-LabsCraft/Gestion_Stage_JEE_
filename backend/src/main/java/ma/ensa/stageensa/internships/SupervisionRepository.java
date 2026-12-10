package ma.ensa.stageensa.internships;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupervisionRepository extends JpaRepository<Supervision, Long> {
    @Query("select s from Supervision s where s.agreementId = :agreement and s.endedAt is null")
    Optional<Supervision> findCurrent(@Param("agreement") Long agreementId);
}
